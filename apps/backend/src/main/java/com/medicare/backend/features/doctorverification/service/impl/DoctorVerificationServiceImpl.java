package com.medicare.backend.features.doctorverification.service.impl;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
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
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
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

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class DoctorVerificationServiceImpl implements DoctorVerificationService {

    private static final int MAX_CERTIFICATION_NUMBER_LENGTH = 100;
    private static final int MAX_SPECIALTY_LENGTH = 100;
    private static final int MAX_HOSPITAL_NAME_LENGTH = 200;
    private static final int MAX_DOCUMENT_URL_LENGTH = 1000;
    private static final int MAX_REJECTION_REASON_LENGTH = 1000;

    private final DoctorVerificationRepository doctorVerificationRepository;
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

        if (currentUser.getRole() == Role.DOCTOR) {
            throw new BadRequestException("Tài khoản đã được xác thực là bác sĩ");
        }

        if (doctorVerificationRepository.existsByUserIdAndStatus(currentUser.getId(), VerificationStatus.PENDING)) {
            throw new BadRequestException("Bạn đã có hồ sơ xác thực bác sĩ đang chờ duyệt");
        }

        DoctorVerification verification = doctorVerificationRepository.findByUserId(currentUser.getId())
                .orElseGet(() -> DoctorVerification.builder()
                        .user(currentUser)
                        .build());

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

        return toResponse(doctorVerificationRepository.save(verification));
    }

    @Override
    @Transactional(readOnly = true)
    public DoctorVerificationResponse getMyRequest() {
        User currentUser = familySecurityUtil.getCurrentUser();
        DoctorVerification verification = doctorVerificationRepository.findByUserId(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("DoctorVerification", "userId", currentUser.getId().toString()));
        return toResponse(verification);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DoctorVerificationResponse> getPendingRequests() {
        return doctorVerificationRepository.findAllByStatusOrderByCreatedAtAsc(VerificationStatus.PENDING)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DoctorVerificationResponse> getPendingRequestsPage(Pageable pageable) {
        return PageResponse.of(doctorVerificationRepository
                .findPageByStatusOrderByCreatedAtAscIdAsc(VerificationStatus.PENDING, pageable)
                .map(this::toResponse));
    }

    @Override
    @Transactional
    public DoctorVerificationResponse approveRequest(Long requestId) {
        LockedVerification locked = lockVerificationAndUser(requestId);
        DoctorVerification verification = locked.verification();

        if (verification.getStatus() == VerificationStatus.APPROVED) {
            throw new BadRequestException("Hồ sơ xác thực bác sĩ đã được phê duyệt");
        }

        User user = locked.user();

        verification.setStatus(VerificationStatus.APPROVED);
        verification.setRejectionReason(null);
        user.setRole(Role.DOCTOR);
        userRepository.save(user);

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
        DoctorVerification verification = lockVerificationAndUser(requestId).verification();

        if (verification.getStatus() == VerificationStatus.APPROVED) {
            throw new BadRequestException("Không thể từ chối hồ sơ bác sĩ đã được phê duyệt");
        }

        verification.setStatus(VerificationStatus.REJECTED);
        verification.setRejectionReason(rejectionReason);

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

        return doctors.stream()
                .map(user -> {
                    DoctorVerification verification = verificationByUserId.get(user.getId());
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
                            .build();
                })
                .toList();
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
        return PageResponse.of(doctors.map(user -> toDoctorSummary(user, verificationByUserId.get(user.getId()))));
    }

    private DoctorSummaryResponse toDoctorSummary(User user, DoctorVerification verification) {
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
                .build();
    }

    @Override
    @Transactional
    public void revokeDoctorRights(Long userId) {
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
            verification.setStatus(VerificationStatus.REJECTED);
            verification.setRejectionReason("Quyền bác sĩ đã bị thu hồi bởi Admin");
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
                .createdAt(verification.getCreatedAt())
                .updatedAt(verification.getUpdatedAt())
                .build();
    }
}
