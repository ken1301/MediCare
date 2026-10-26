package com.medicare.backend.features.doctorverification.service.impl;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.doctorverification.dto.request.ApproveDoctorVerificationRequest;
import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.community.entity.ChatGroup;
import com.medicare.backend.features.community.entity.UserGroupMembership;
import com.medicare.backend.features.community.enums.GroupRole;
import com.medicare.backend.features.community.repository.ChatGroupRepository;
import com.medicare.backend.features.community.repository.GroupPostRepository;
import com.medicare.backend.features.community.repository.UserGroupMembershipRepository;
import com.medicare.backend.features.community.repository.SocialGroupRepository;
import com.medicare.backend.features.community.entity.SocialGroup;
import com.medicare.backend.features.doctorverification.dto.request.RejectDoctorVerificationRequest;
import com.medicare.backend.features.doctorverification.dto.request.SubmitDoctorVerificationRequest;
import com.medicare.backend.features.doctorverification.dto.response.DoctorSummaryResponse;
import com.medicare.backend.features.doctorverification.dto.response.DoctorVerificationResponse;
import com.medicare.backend.features.doctorverification.dto.response.DoctorVerificationReviewAuditResponse;
import com.medicare.backend.features.doctorverification.entity.DoctorVerificationAudit;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.enums.DoctorVerificationDecision;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationAuditRepository;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import com.medicare.backend.features.doctorverification.service.DoctorVerificationService;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.media.service.MediaService;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.time.Instant;
import java.time.LocalDate;

@Service
@RequiredArgsConstructor
public class DoctorVerificationServiceImpl implements DoctorVerificationService {

    private static final int MAX_CERTIFICATION_NUMBER_LENGTH = 100;
    private static final int MAX_SPECIALTY_LENGTH = 100;
    private static final int MAX_HOSPITAL_NAME_LENGTH = 200;
    private static final int MAX_DOCUMENT_URL_LENGTH = 1000;
    private static final int MAX_REJECTION_REASON_LENGTH = 1000;
    private static final int MAX_REVIEW_TEXT_LENGTH = 4000;
    private static final int MAX_NO_EXPIRY_REASON_LENGTH = 1000;
    private static final String REVIEW_METHOD_UPLOADED_DOCUMENTS = "UPLOADED_DOCUMENTS";
    private static final String REVIEW_METHOD_ADMIN_ACTION = "ADMIN_ACTION";

    private final DoctorVerificationRepository doctorVerificationRepository;
    private final DoctorVerificationAuditRepository doctorVerificationAuditRepository;
    private final UserRepository userRepository;
    private final FamilySecurityUtil familySecurityUtil;
    private final ChatGroupRepository chatGroupRepository;
    private final GroupPostRepository groupPostRepository;
    private final UserGroupMembershipRepository membershipRepository;
    private final SocialGroupRepository socialGroupRepository;
    private final NotificationService notificationService;
    private final BookingRequestRepository bookingRequestRepository;
    private final AppointmentRepository appointmentRepository;
    private final MediaService mediaService;

    @Override
    @Transactional
    public DoctorVerificationResponse submitRequest(SubmitDoctorVerificationRequest request) {
        if (request == null) {
            throw new BadRequestException("Doctor verification request is required");
        }
        String certificationNumber = requireBoundedText(request.getCertificationNumber(),
                "Vui lòng nhập số chứng chỉ hành nghề", MAX_CERTIFICATION_NUMBER_LENGTH,
                "Số chứng chỉ hành nghề");
        String specialty = requireBoundedText(request.getSpecialty(), "Vui lòng nhập chuyên khoa",
                MAX_SPECIALTY_LENGTH, "Chuyên khoa");
        String hospitalName = requireBoundedText(request.getHospitalName(),
                "Vui lòng nhập bệnh viện hoặc phòng khám", MAX_HOSPITAL_NAME_LENGTH,
                "Tên bệnh viện hoặc phòng khám");
        validateDocumentUrl(request.getDocumentUrl());
        User authenticatedUser = familySecurityUtil.getCurrentUser();
        User currentUser = userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(authenticatedUser.getId()))
                .stream()
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("User", authenticatedUser.getId()));

        if (currentUser.getRole() != Role.USER) {
            throw new BadRequestException("Chỉ tài khoản người dùng mới được gửi hồ sơ xác thực bác sĩ");
        }

        DoctorVerification verification = doctorVerificationRepository.findByUserId(currentUser.getId())
                .orElseGet(() -> DoctorVerification.builder()
                        .user(currentUser)
                        .build());

        // A pending application with retained evidence is already reviewable and
        // must not be replaced by another submission. If the private document
        // was purged or is missing, let the applicant upload a replacement so
        // pre-V43 accounts can complete the selected ADMIN re-review flow.
        if (verification.getStatus() == VerificationStatus.PENDING
                && verification.getDocumentUrl() != null
                && !verification.getDocumentUrl().isBlank()
                && verification.getDocumentPurgedAt() == null) {
            throw new BadRequestException("Bạn đã có hồ sơ xác thực bác sĩ đang chờ duyệt");
        }

        if (verification.getId() != null
                && doctorVerificationAuditRepository.existsByDoctorVerificationIdAndDecision(
                verification.getId(), DoctorVerificationDecision.REVOKED)) {
            throw new BadRequestException(
                    "Quyền bác sĩ của tài khoản đã bị thu hồi; vui lòng liên hệ quản trị viên");
        }

        if (verification.getStatus() == VerificationStatus.APPROVED) {
            throw new BadRequestException("Hồ sơ xác thực bác sĩ đã được phê duyệt");
        }

        String canonicalDocumentUrl = mediaService.bindVerificationDocumentUrl(
                request.getDocumentUrl(),
                currentUser.getId(),
                verification.getDocumentUrl()
        );

        verification.setCertificationNumber(certificationNumber);
        verification.setSpecialty(specialty);
        verification.setHospitalName(hospitalName);
        verification.setDocumentUrl(canonicalDocumentUrl);
        verification.setDocumentPurgedAt(null);
        verification.setCleanupAttempts(0);
        verification.setCleanupLastAttemptAt(null);
        verification.setStatus(VerificationStatus.PENDING);
        verification.setRejectionReason(null);
        verification.setCredentialValidUntil(null);
        verification.setCredentialNoExpiryConfirmed(false);
        verification.setCredentialNoExpiryReason(null);

        return toResponse(doctorVerificationRepository.save(verification), null);
    }

    @Override
    @Transactional(readOnly = true)
    public DoctorVerificationResponse getMyRequest() {
        User currentUser = familySecurityUtil.getCurrentUser();
        DoctorVerification verification = doctorVerificationRepository.findByUserId(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("DoctorVerification", "userId", currentUser.getId().toString()));
        // Reviewer identity, internal notes, and the evidence snapshot are ADMIN-only.
        return toResponse(verification, null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DoctorVerificationResponse> getPendingRequests() {
        return toResponses(doctorVerificationRepository.findAllByStatusOrderByCreatedAtAsc(VerificationStatus.PENDING));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DoctorVerificationResponse> getPendingRequestsPage(Pageable pageable) {
        Page<DoctorVerification> page = doctorVerificationRepository
                .findPageByStatusOrderByCreatedAtAscIdAsc(VerificationStatus.PENDING, pageable);
        Map<Long, DoctorVerificationAudit> latestAudits = loadLatestAudits(page.getContent());
        return PageResponse.of(page.map(verification -> toResponse(verification, latestAudits.get(verification.getId()))));
    }

    @Override
    @Transactional
    public DoctorVerificationResponse approveRequest(Long requestId, ApproveDoctorVerificationRequest request) {
        if (request == null) {
            throw new BadRequestException("Doctor verification approval request is required");
        }
        String verifiedScope = requireBoundedText(request.getVerifiedScope(),
                "Vui lòng nhập phạm vi đã xác minh", MAX_REVIEW_TEXT_LENGTH, "Phạm vi đã xác minh");
        String reviewNotes = requireBoundedText(request.getReviewNotes(),
                "Vui lòng nhập ghi chú đánh giá", MAX_REVIEW_TEXT_LENGTH, "Ghi chú đánh giá");
        LocalDate credentialValidUntil = request.getCredentialValidUntil();
        boolean credentialNoExpiryConfirmed = Boolean.TRUE.equals(request.getCredentialNoExpiryConfirmed());
        String credentialNoExpiryReason = trimToNull(request.getCredentialNoExpiryReason());
        if (credentialValidUntil != null) {
            if (credentialValidUntil.isBefore(LocalDate.now(DoctorCredentialPolicy.BUSINESS_ZONE))) {
                throw new BadRequestException("Không thể phê duyệt chứng chỉ đã hết hạn");
            }
            if (credentialNoExpiryConfirmed || credentialNoExpiryReason != null) {
                throw new BadRequestException("Không thể đồng thời khai báo ngày hết hạn và không hết hạn");
            }
        } else {
            if (!credentialNoExpiryConfirmed) {
                throw new BadRequestException(
                        "Cần xác nhận rõ chứng chỉ không có ngày hết hạn trên tài liệu đã tải lên");
            }
            credentialNoExpiryReason = requireBoundedText(
                    request.getCredentialNoExpiryReason(),
                    "Vui lòng nêu lý do xác nhận chứng chỉ không có ngày hết hạn",
                    MAX_NO_EXPIRY_REASON_LENGTH,
                    "Lý do không có ngày hết hạn");
        }
        User reviewer = requireAdminReviewer();
        LockedVerification locked = lockVerificationAndUser(requestId);
        DoctorVerification verification = locked.verification();
        requireReviewablePendingRequest(verification, locked.user());
        User user = locked.user();

        verification.setStatus(VerificationStatus.APPROVED);
        verification.setRejectionReason(null);
        verification.setCredentialValidUntil(credentialValidUntil);
        verification.setCredentialNoExpiryConfirmed(credentialNoExpiryConfirmed);
        verification.setCredentialNoExpiryReason(credentialNoExpiryReason);
        user.setRole(Role.DOCTOR);
        userRepository.save(user);

        doctorVerificationAuditRepository.save(createAudit(
                verification,
                reviewer,
                DoctorVerificationDecision.APPROVED,
                REVIEW_METHOD_UPLOADED_DOCUMENTS,
                verifiedScope,
                reviewNotes,
                credentialValidUntil,
                credentialNoExpiryConfirmed,
                credentialNoExpiryReason
        ));

        createCommunityChannelsForDoctor(verification, user);

        DoctorVerification saved = doctorVerificationRepository.save(verification);
        notifyDoctorVerificationUser(
                saved,
                "Hồ sơ bác sĩ đã được duyệt",
                "Bạn đã được cấp quyền bác sĩ trên MediCare."
        );
        return toResponse(saved);
    }

    @Override
    @Transactional
    public DoctorVerificationResponse rejectRequest(Long requestId, RejectDoctorVerificationRequest request) {
        if (request == null) {
            throw new BadRequestException("Doctor verification rejection request is required");
        }
        String rejectionReason = requireBoundedText(request.getRejectionReason(),
                "Vui lòng nhập lý do từ chối", MAX_REJECTION_REASON_LENGTH, "Lý do từ chối");
        User reviewer = requireAdminReviewer();
        LockedVerification locked = lockVerificationAndUser(requestId);
        DoctorVerification verification = locked.verification();
        requireReviewablePendingRequest(verification, locked.user());

        verification.setStatus(VerificationStatus.REJECTED);
        verification.setRejectionReason(rejectionReason);
        verification.setCredentialValidUntil(null);
        verification.setCredentialNoExpiryConfirmed(false);
        verification.setCredentialNoExpiryReason(null);
        doctorVerificationAuditRepository.save(createAudit(
                verification,
                reviewer,
                DoctorVerificationDecision.REJECTED,
                REVIEW_METHOD_UPLOADED_DOCUMENTS,
                null,
                rejectionReason,
                null
        ));

        DoctorVerification saved = doctorVerificationRepository.save(verification);
        notifyDoctorVerificationUser(
                saved,
                "Hồ sơ bác sĩ bị từ chối",
                "Hồ sơ xác thực bác sĩ của bạn bị từ chối: " + saved.getRejectionReason()
        );
        return toResponse(saved);
    }

    private LockedVerification lockVerificationAndUser(Long requestId) {
        DoctorVerification snapshot = doctorVerificationRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("DoctorVerification", requestId));
        if (snapshot.getUser() == null || snapshot.getUser().getId() == null) {
            throw new ResourceNotFoundException("Không tìm thấy người dùng của hồ sơ xác thực bác sĩ");
        }

        Long userId = snapshot.getUser().getId();
        User user = userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(userId)).stream()
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
        DoctorVerification verification = doctorVerificationRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("DoctorVerification", requestId));

        if (verification.getUser() == null || !userId.equals(verification.getUser().getId())) {
            throw new BadRequestException("Chủ sở hữu hồ sơ xác thực bác sĩ đã thay đổi");
        }
        return new LockedVerification(verification, user);
    }

    private User requireAdminReviewer() {
        User reviewer = familySecurityUtil.getCurrentUser();
        if (reviewer == null || reviewer.getId() == null || reviewer.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Only administrators may review doctor verification requests");
        }
        return reviewer;
    }

    private void requireReviewablePendingRequest(DoctorVerification verification, User applicant) {
        if (verification.getStatus() != VerificationStatus.PENDING) {
            throw new BadRequestException("Chỉ hồ sơ đang chờ duyệt mới có thể được đánh giá");
        }
        if (applicant.getRole() != Role.USER) {
            throw new BadRequestException("Chỉ hồ sơ của tài khoản người dùng mới có thể được đánh giá");
        }
        if (verification.getDocumentUrl() == null || verification.getDocumentUrl().isBlank()
                || verification.getDocumentPurgedAt() != null) {
            throw new BadRequestException("Không tìm thấy tài liệu xác thực đã tải lên");
        }
    }

    private DoctorVerificationAudit createAudit(
            DoctorVerification verification,
            User reviewer,
            DoctorVerificationDecision decision,
            String reviewMethod,
            String verifiedScope,
            String reviewNotes,
            java.time.LocalDate credentialValidUntil) {
        return createAudit(verification, reviewer, decision, reviewMethod, verifiedScope, reviewNotes,
                credentialValidUntil, false, null);
    }

    private DoctorVerificationAudit createAudit(
            DoctorVerification verification,
            User reviewer,
            DoctorVerificationDecision decision,
            String reviewMethod,
            String verifiedScope,
            String reviewNotes,
            java.time.LocalDate credentialValidUntil,
            boolean credentialNoExpiryConfirmed,
            String credentialNoExpiryReason) {
        return DoctorVerificationAudit.builder()
                .doctorVerificationId(verification.getId())
                .decision(decision)
                .reviewerUserId(reviewer.getId())
                .decidedAt(Instant.now())
                .reviewMethod(reviewMethod)
                .evidenceDocumentUrl(verification.getDocumentUrl())
                .evidenceCertificationNumber(verification.getCertificationNumber())
                .evidenceSpecialty(verification.getSpecialty())
                .evidenceHospitalName(verification.getHospitalName())
                .verifiedScope(verifiedScope)
                .reviewNotes(reviewNotes)
                .credentialValidUntil(credentialValidUntil)
                .credentialNoExpiryConfirmed(credentialNoExpiryConfirmed)
                .credentialNoExpiryReason(credentialNoExpiryReason)
                .build();
    }

    private String requireBoundedText(String value, String requiredMessage, int maxLength, String fieldLabel) {
        if (value == null || value.trim().isEmpty()) {
            throw new BadRequestException(requiredMessage);
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw new BadRequestException(fieldLabel + " không được vượt quá " + maxLength + " ký tự");
        }
        return normalized;
    }

    private void validateDocumentUrl(String documentUrl) {
        if (documentUrl == null || documentUrl.trim().isEmpty()) {
            throw new BadRequestException("Vui lòng tải lên ảnh chứng chỉ");
        }
        if (documentUrl.length() > MAX_DOCUMENT_URL_LENGTH) {
            throw new BadRequestException("Đường dẫn tài liệu không được vượt quá "
                    + MAX_DOCUMENT_URL_LENGTH + " ký tự");
        }
    }

    private record LockedVerification(DoctorVerification verification, User user) {
    }

    @Override
    @Transactional(readOnly = true)
    public List<DoctorSummaryResponse> getAllDoctors() {
        List<User> doctors = userRepository.findAllByRoleOrderByCreatedAtDesc(Role.DOCTOR);
        if (doctors.isEmpty()) {
            return List.of();
        }

        Map<Long, DoctorVerification> verificationByUserId = new HashMap<>();
        List<Long> doctorIds = doctors.stream()
                .map(User::getId)
                .filter(java.util.Objects::nonNull)
                .toList();
        if (!doctorIds.isEmpty()) {
            for (DoctorVerification verification : doctorVerificationRepository.findAllByUserIdIn(doctorIds)) {
                if (verification.getUser() != null && verification.getUser().getId() != null) {
                    verificationByUserId.putIfAbsent(verification.getUser().getId(), verification);
                }
            }
        }

        Map<Long, DoctorVerificationAudit> latestAudits =
                loadLatestAudits(new java.util.ArrayList<>(verificationByUserId.values()));
        return doctors.stream().map(user -> {
            DoctorVerification verification = verificationByUserId.get(user.getId());
            DoctorVerificationAudit latestAudit = verification != null && verification.getId() != null
                    ? latestAudits.get(verification.getId())
                    : null;
            return toDoctorSummary(user, verification, latestAudit);
        }).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DoctorSummaryResponse> getAllDoctorsPage(Pageable pageable) {
        Page<User> doctors = userRepository.findByRoleOrderByCreatedAtDescIdDesc(Role.DOCTOR, pageable);
        List<Long> doctorIds = doctors.getContent().stream()
                .map(User::getId)
                .filter(java.util.Objects::nonNull)
                .toList();
        Map<Long, DoctorVerification> verificationByUserId = new HashMap<>();
        if (!doctorIds.isEmpty()) {
            for (DoctorVerification verification : doctorVerificationRepository.findAllByUserIdIn(doctorIds)) {
                if (verification.getUser() != null && verification.getUser().getId() != null) {
                    verificationByUserId.putIfAbsent(verification.getUser().getId(), verification);
                }
            }
        }
        Map<Long, DoctorVerificationAudit> latestAudits =
                loadLatestAudits(new java.util.ArrayList<>(verificationByUserId.values()));
        return PageResponse.of(doctors.map(user -> {
            DoctorVerification verification = verificationByUserId.get(user.getId());
            return toDoctorSummary(
                    user,
                    verification,
                    verification != null ? latestAudits.get(verification.getId()) : null);
        }));
    }

    private DoctorSummaryResponse toDoctorSummary(
            User user, DoctorVerification verification, DoctorVerificationAudit latestAudit) {
        return DoctorSummaryResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .avatarUrl(user.getAvatarUrl())
                .certificationNumber(verification != null ? verification.getCertificationNumber() : null)
                .specialty(verification != null ? verification.getSpecialty() : null)
                .hospitalName(verification != null ? verification.getHospitalName() : null)
                .documentUrl(verification != null ? verification.getDocumentUrl() : null)
                .approvedAt(verification != null ? verification.getUpdatedAt() : null)
                .credentialValidUntil(verification != null ? verification.getCredentialValidUntil() : null)
                .credentialNoExpiryConfirmed(verification != null && verification.isCredentialNoExpiryConfirmed())
                .verifiedScope(latestAudit != null
                        && latestAudit.getDecision() == DoctorVerificationDecision.APPROVED
                        ? latestAudit.getVerifiedScope()
                        : null)
                .build();
    }

    @Override
    @Transactional
    public void revokeDoctorRights(Long userId) {
        User reviewer = requireAdminReviewer();
        User user = userRepository.findAllByIdInOrderByIdAscForUpdate(List.of(userId)).stream()
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));

        if (user.getRole() != Role.DOCTOR) {
            throw new BadRequestException("Tài khoản này không phải bác sĩ");
        }

        List<BookingStatus> nonTerminalStatuses = List.of(
                BookingStatus.PENDING,
                BookingStatus.APPROVED,
                BookingStatus.ACTIVE,
                BookingStatus.RESTRICTED
        );

        List<BookingRequest> openBookings = bookingRequestRepository.findAllByDoctorIdAndStatusInOrderByIdAsc(
                userId,
                nonTerminalStatuses
        );

        Set<Long> notifiedPatientIds = new HashSet<>();
        for (BookingRequest booking : openBookings) {
            booking.setStatus(BookingStatus.CANCELLED);
            booking.setCancellationReason("Doctor privileges revoked by administrator");

            if (booking.getAppointment() != null) {
                Appointment appointment = booking.getAppointment();
                if (appointment.getStatus() == AppointmentStatus.SCHEDULED) {
                    appointment.setStatus(AppointmentStatus.CANCELLED);
                    appointmentRepository.save(appointment);
                }
            }

            bookingRequestRepository.save(booking);

            if (booking.getPatient() != null && notifiedPatientIds.add(booking.getPatient().getId())) {
                notificationService.createNotificationForUser(
                        booking.getPatient(),
                        "Lịch hẹn/tư vấn đã bị hủy",
                        "Lịch hẹn hoặc yêu cầu tư vấn của bạn đã bị hủy do quyền bác sĩ bị thu hồi bởi quản trị viên.",
                        NotificationType.APPOINTMENT,
                        "BOOKING_REQUEST",
                        booking.getId()
                );
            }
        }

        user.setRole(Role.USER);
        userRepository.save(user);

        doctorVerificationRepository.findByUserId(userId).ifPresent(verification -> {
            String revocationReason = "Quyền bác sĩ đã bị thu hồi bởi Admin";
            doctorVerificationAuditRepository.save(createAudit(
                    verification,
                    reviewer,
                    DoctorVerificationDecision.REVOKED,
                    REVIEW_METHOD_ADMIN_ACTION,
                    null,
                    revocationReason,
                    null
            ));
            verification.setStatus(VerificationStatus.REJECTED);
            verification.setRejectionReason(revocationReason);
            verification.setCredentialValidUntil(null);
            verification.setCredentialNoExpiryConfirmed(false);
            verification.setCredentialNoExpiryReason(null);
            DoctorVerification saved = doctorVerificationRepository.save(verification);
            notifyDoctorVerificationUser(
                    saved,
                    "Quyền bác sĩ đã bị thu hồi",
                    "Quyền bác sĩ của bạn đã bị thu hồi bởi quản trị viên."
            );
        });

        chatGroupRepository.findByLeadDoctorIdAndIsPrivateTrue(userId).ifPresent(privateGroup -> {
            groupPostRepository.clearRepliesByChatGroupId(privateGroup.getId());
            groupPostRepository.deleteAllByChatGroupId(privateGroup.getId());
            membershipRepository.deleteAllByGroupId(privateGroup.getId());
            chatGroupRepository.delete(privateGroup);
        });
    }

    private void createCommunityChannelsForDoctor(DoctorVerification verification, User user) {
        String specialty = normalizeSpecialty(verification.getSpecialty());

        ChatGroup publicGroup = chatGroupRepository.findFirstByCategoryIgnoreCaseAndIsPrivateFalse(specialty)
                .orElseGet(() -> chatGroupRepository.save(ChatGroup.builder()
                        .name("Cộng đồng " + specialty)
                        .description("Không gian trao đổi kiến thức và kinh nghiệm chăm sóc sức khỏe về " + specialty + ".")
                        .category(specialty)
                        .tags(specialty)
                        .isPrivate(false)
                        .build()));
        ensureHostMembership(publicGroup, user);

        if (chatGroupRepository.findByLeadDoctorIdAndIsPrivateTrue(user.getId()).isEmpty()) {
            ChatGroup privateGroup = chatGroupRepository.save(ChatGroup.builder()
                    .name("Phòng tư vấn - BS. " + resolveDoctorDisplayName(user))
                    .description("Phòng tư vấn riêng của bác sĩ " + resolveDoctorDisplayName(user) + ".")
                    .category(specialty)
                    .tags(specialty + ", tư vấn bác sĩ")
                    .isPrivate(true)
                    .leadDoctor(user)
                    .build());
            ensureHostMembership(privateGroup, user);
        }

        socialGroupRepository.findFirstByCategoryIgnoreCase(specialty)
                .orElseGet(() -> socialGroupRepository.save(SocialGroup.builder()
                        .name("Cộng đồng " + specialty)
                        .description("Không gian mạng xã hội về " + specialty + ".")
                        .category(specialty)
                        .build()));
    }

    private void ensureHostMembership(ChatGroup group, User user) {
        membershipRepository.findByGroupIdAndUserId(group.getId(), user.getId())
                .orElseGet(() -> membershipRepository.save(UserGroupMembership.builder()
                        .group(group)
                        .user(user)
                        .groupRole(GroupRole.HOST)
                        .build()));
    }

    private void notifyDoctorVerificationUser(DoctorVerification verification, String title, String message) {
        notificationService.createNotificationForUser(
                verification.getUser(),
                title,
                message,
                NotificationType.SYSTEM,
                "DOCTOR_VERIFICATION",
                verification.getId()
        );
    }

    private String normalizeSpecialty(String specialty) {
        if (specialty == null || specialty.trim().isEmpty()) {
            throw new BadRequestException("Chuyên khoa của hồ sơ bác sĩ không hợp lệ");
        }
        return specialty.trim();
    }

    private String resolveDoctorDisplayName(User user) {
        if (user.getFullName() != null && !user.getFullName().trim().isEmpty()) {
            return user.getFullName().trim();
        }
        return user.getEmail();
    }

    private DoctorVerificationResponse toResponse(DoctorVerification verification) {
        if (verification.getId() == null) {
            return toResponse(verification, null);
        }
        Map<Long, DoctorVerificationAudit> latestAudits = loadLatestAudits(List.of(verification));
        return toResponse(verification, latestAudits.get(verification.getId()));
    }

    private List<DoctorVerificationResponse> toResponses(List<DoctorVerification> verifications) {
        Map<Long, DoctorVerificationAudit> latestAudits = loadLatestAudits(verifications);
        return verifications.stream()
                .map(verification -> toResponse(verification, latestAudits.get(verification.getId())))
                .toList();
    }

    private Map<Long, DoctorVerificationAudit> loadLatestAudits(List<DoctorVerification> verifications) {
        List<Long> verificationIds = verifications.stream()
                .map(DoctorVerification::getId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        if (verificationIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, DoctorVerificationAudit> latestByVerificationId = new HashMap<>();
        doctorVerificationAuditRepository.findLatestByDoctorVerificationIds(verificationIds)
                .forEach(audit -> latestByVerificationId.put(audit.getDoctorVerificationId(), audit));
        return latestByVerificationId;
    }

    private DoctorVerificationResponse toResponse(
            DoctorVerification verification,
            DoctorVerificationAudit latestAudit) {
        User user = verification.getUser();
        return DoctorVerificationResponse.builder()
                .id(verification.getId())
                .userId(user != null ? user.getId() : null)
                .userEmail(user != null ? user.getEmail() : null)
                .userFullName(user != null ? user.getFullName() : null)
                .certificationNumber(verification.getCertificationNumber())
                .specialty(verification.getSpecialty())
                .hospitalName(verification.getHospitalName())
                .documentUrl(verification.getDocumentUrl())
                .status(verification.getStatus())
                .rejectionReason(verification.getRejectionReason())
                .credentialValidUntil(verification.getCredentialValidUntil())
                .credentialNoExpiryConfirmed(verification.isCredentialNoExpiryConfirmed())
                .latestAudit(toAuditResponse(latestAudit))
                .createdAt(verification.getCreatedAt())
                .updatedAt(verification.getUpdatedAt())
                .build();
    }

    private DoctorVerificationReviewAuditResponse toAuditResponse(DoctorVerificationAudit audit) {
        if (audit == null) {
            return null;
        }
        return DoctorVerificationReviewAuditResponse.builder()
                .decision(audit.getDecision())
                .reviewerUserId(audit.getReviewerUserId())
                .decidedAt(audit.getDecidedAt())
                .reviewMethod(audit.getReviewMethod())
                .evidenceDocumentUrl(audit.getEvidenceDocumentUrl())
                .evidenceCertificationNumber(audit.getEvidenceCertificationNumber())
                .evidenceSpecialty(audit.getEvidenceSpecialty())
                .evidenceHospitalName(audit.getEvidenceHospitalName())
                .verifiedScope(audit.getVerifiedScope())
                .reviewNotes(audit.getReviewNotes())
                .credentialValidUntil(audit.getCredentialValidUntil())
                .credentialNoExpiryConfirmed(audit.isCredentialNoExpiryConfirmed())
                .credentialNoExpiryReason(audit.getCredentialNoExpiryReason())
                .build();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
