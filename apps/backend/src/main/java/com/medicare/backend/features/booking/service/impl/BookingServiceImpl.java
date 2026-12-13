package com.medicare.backend.features.booking.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.core.security.AuthenticationContext;
import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.booking.dto.request.CancelBookingRequest;
import com.medicare.backend.features.booking.dto.request.ConfirmBookingScheduleRequest;
import com.medicare.backend.features.booking.dto.request.CreateBookingRequest;
import com.medicare.backend.features.booking.dto.request.RescheduleBookingRequest;
import com.medicare.backend.features.booking.dto.request.DeclineRescheduleRequest;
import com.medicare.backend.features.booking.dto.request.RejectBookingRequest;
import com.medicare.backend.features.booking.dto.response.BookingResponse;
import com.medicare.backend.features.booking.dto.response.DoctorBookingCapacityResponse;
import com.medicare.backend.features.booking.dto.response.ConsultationThreadInboxResponse;
import com.medicare.backend.features.booking.dto.response.ConsultationThreadResponse;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.entity.ConsultationThread;
import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.booking.repository.ConsultationThreadRepository;
import com.medicare.backend.features.booking.service.BookingService;
import com.medicare.backend.features.doctorverification.dto.response.DoctorSummaryResponse;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.family.repository.FamilyRepository;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Objects;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BookingServiceImpl implements BookingService {

    private static final int MAX_REJECTION_REASON_LENGTH = 2000;
    private static final int MAX_CANCELLATION_REASON_LENGTH = 2000;
    private static final int MAX_CONFIRMED_LOCATION_LENGTH = 300;
    private static final int MAX_CONFIRMED_NOTE_LENGTH = 2000;
    private static final int MAX_PATIENT_NOTE_LENGTH = 2000;
    private static final int MAX_PREFERRED_TIME_NOTE_LENGTH = 300;
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalTime AFTERNOON_START = LocalTime.NOON;
    private static final List<BookingStatus> CAPACITY_BOOKING_STATUSES = List.of(
            BookingStatus.APPROVED, BookingStatus.ACTIVE, BookingStatus.RESTRICTED, BookingStatus.COMPLETED);
    private static final List<BookingStatus> EXACT_SLOT_BOOKING_STATUSES = List.of(
            BookingStatus.APPROVED, BookingStatus.ACTIVE, BookingStatus.RESTRICTED);

    @Value("${medicare.booking.capacity-per-shift:10}")
    private int capacityPerShift = 10;

    private final BookingRequestRepository bookingRequestRepository;
    private final ConsultationThreadRepository consultationThreadRepository;
    private final UserRepository userRepository;
    private final DoctorVerificationRepository doctorVerificationRepository;
    private final DoctorCredentialPolicy doctorCredentialPolicy;
    private final HealthProfileRepository healthProfileRepository;
    private final AppointmentRepository appointmentRepository;
    private final FamilySecurityUtil familySecurityUtil;
    private final FamilyRepository familyRepository;
    private final NotificationService notificationService;

    @Override
    @Transactional(readOnly = true)
    public List<DoctorSummaryResponse> getAvailableDoctors() {
        return doctorVerificationRepository.findEligibleDoctors(
                        VerificationStatus.APPROVED, Role.DOCTOR, doctorCredentialPolicy.businessDate()).stream()
                .map(this::toDoctorSummary)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DoctorSummaryResponse> getAvailableDoctorsPage(Pageable pageable) {
        return PageResponse.of(doctorVerificationRepository
                .findPageByStatusAndUserRoleAndUserActive(
                        VerificationStatus.APPROVED, Role.DOCTOR, doctorCredentialPolicy.businessDate(), pageable)
                .map(this::toDoctorSummary));
    }

    @Override
    @Transactional(readOnly = true)
    public DoctorBookingCapacityResponse getDoctorCapacity(Long doctorId, LocalDate date) {
        if (doctorId == null || doctorId <= 0) {
            throw new BadRequestException("Doctor ID must be positive");
        }
        if (date == null) {
            throw new BadRequestException("date is required");
        }
        validateCapacityConfiguration();
        User doctor = userRepository.findById(doctorId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", doctorId.toString()));
        ensureDoctorIsApproved(doctor);

        Instant start = date.atStartOfDay(BUSINESS_ZONE).toInstant();
        Instant noon = date.atTime(AFTERNOON_START).atZone(BUSINESS_ZONE).toInstant();
        Instant nextDay = date.plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant();
        int morningUsed = Math.toIntExact(bookingRequestRepository
                .countByDoctorIdAndRequestTypeAndStatusInAndScheduledAtGreaterThanEqualAndScheduledAtLessThan(
                        doctorId, BookingRequestType.OFFLINE_CLINIC, CAPACITY_BOOKING_STATUSES, start, noon));
        int afternoonUsed = Math.toIntExact(bookingRequestRepository
                .countByDoctorIdAndRequestTypeAndStatusInAndScheduledAtGreaterThanEqualAndScheduledAtLessThan(
                        doctorId, BookingRequestType.OFFLINE_CLINIC, CAPACITY_BOOKING_STATUSES, noon, nextDay));
        return DoctorBookingCapacityResponse.builder()
                .morningRemaining(Math.max(0, capacityPerShift - morningUsed))
                .afternoonRemaining(Math.max(0, capacityPerShift - afternoonUsed))
                .capacityPerShift(capacityPerShift)
                .build();
    }

    @Override
    @Transactional
    public BookingResponse createBookingRequest(CreateBookingRequest request) {
        if (request == null) {
            throw new BadRequestException("Booking request is required");
        }
        if (request.getDoctorId() == null) {
            throw new BadRequestException("Doctor ID is required");
        }
        if (request.getDoctorId() <= 0) {
            throw new BadRequestException("Doctor ID must be positive");
        }
        if (request.getHealthProfileId() == null || request.getHealthProfileId() <= 0) {
            throw new BadRequestException("healthProfileId must be positive");
        }
        if (request.getFamilyId() != null && request.getFamilyId() <= 0) {
            throw new BadRequestException("familyId must be positive");
        }
        if (request.getRequestType() == null) {
            throw new BadRequestException("Request type is required");
        }
        if (request.getPreferredAt() != null
                && request.getRequestType() != BookingRequestType.OFFLINE_CLINIC) {
            throw new BadRequestException("preferredAt chỉ áp dụng cho lịch khám trực tiếp.");
        }
        if (request.getPreferredAt() != null && request.getPreferredAt().isBefore(Instant.now())) {
            throw new BadRequestException("preferredAt must be in the future");
        }
        String patientNote = trimToNull(request.getNote());
        if (patientNote == null) {
            throw new BadRequestException("Note is required");
        }
        if (patientNote.length() > MAX_PATIENT_NOTE_LENGTH) {
            throw new BadRequestException("Patient note must be at most 2000 characters");
        }
        String preferredTimeNote = trimToNull(request.getPreferredTimeNote());
        if (preferredTimeNote != null && preferredTimeNote.length() > MAX_PREFERRED_TIME_NOTE_LENGTH) {
            throw new BadRequestException("Preferred schedule must be at most 300 characters");
        }

        String email = AuthenticationContext.requireName();
        
        User patientLookup = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        if (patientLookup.getId().equals(request.getDoctorId())) {
            throw new BadRequestException("Bệnh nhân không được phép đặt lịch với chính mình.");
        }

        // Security check for Health Profile
        familySecurityUtil.checkCanWriteHealthProfile(request.getHealthProfileId());
        HealthProfile healthProfile = healthProfileRepository.findByIdAndDeletedAtIsNull(request.getHealthProfileId())
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "id", request.getHealthProfileId().toString()));

        String familyName = healthProfile.getFamily() != null ? healthProfile.getFamily().getName() : null;
        if (request.getFamilyId() != null) {
            familySecurityUtil.checkUserBelongsToFamily(request.getFamilyId());
            if (healthProfile.getFamily() != null
                    && !request.getFamilyId().equals(healthProfile.getFamily().getId())) {
                throw new AccessDeniedException("Hồ sơ sức khỏe không thuộc gia đình đang chọn.");
            }
            familyName = familyRepository.findById(request.getFamilyId())
                    .map(com.medicare.backend.features.family.entity.Family::getName)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Family", "id", request.getFamilyId().toString()));
        }

        // Deterministic ordered lock for patient + doctor
        List<Long> orderedUserIds = java.util.stream.Stream.of(patientLookup.getId(), request.getDoctorId())
                .distinct()
                .sorted()
                .toList();

        List<User> lockedUsers = userRepository.findAllByIdInOrderByIdAscForUpdate(orderedUserIds);

        User patient = lockedUsers.stream()
                .filter(u -> u.getId().equals(patientLookup.getId()))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", patientLookup.getId().toString()));

        User doctor = lockedUsers.stream()
                .filter(u -> u.getId().equals(request.getDoctorId()))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", request.getDoctorId().toString()));

        if (doctor.getRole() != Role.DOCTOR) {
            throw new BadRequestException("Tài khoản không phải là bác sĩ.");
        }

        if (!Boolean.TRUE.equals(doctor.getIsActive())) {
            throw new BadRequestException("Bác sĩ hiện không hoạt động.");
        }

        boolean isVerified = doctorVerificationRepository.existsByUserIdAndStatus(
                doctor.getId(), VerificationStatus.APPROVED);
        if (!isVerified || !doctorCredentialPolicy.isEligibleDoctor(doctor)) {
            throw new BadRequestException("Hồ sơ bác sĩ chưa được duyệt hoặc không còn hiệu lực.");
        }

        // The ordered patient/doctor locks serialize concurrent retries. Recheck access
        // above, then replay before capacity or active-chat rules can reject our own write.
        if (request.getClientRequestId() != null) {
            BookingRequest prior = bookingRequestRepository
                    .findByPatientIdAndClientRequestId(patient.getId(), request.getClientRequestId())
                    .orElse(null);
            if (prior != null) {
                if (!Objects.equals(prior.getDoctor().getId(), doctor.getId())
                        || prior.getHealthProfile() == null
                        || !Objects.equals(prior.getHealthProfile().getId(), healthProfile.getId())
                        || !Objects.equals(prior.getRequestedFamilyId(), request.getFamilyId())
                        || prior.getRequestType() != request.getRequestType()
                        || !Objects.equals(prior.getNote(), patientNote)
                        || !Objects.equals(prior.getPreferredTimeNote(), preferredTimeNote)
                        || !Objects.equals(prior.getPreferredAt(), request.getPreferredAt())) {
                    throw new BadRequestException("Mã yêu cầu đã được dùng cho nội dung đặt khám khác.");
                }
                return mapToResponse(prior);
            }
        }

        if (request.getPreferredAt() != null) {
            validateCapacityConfiguration();
            ensureShiftHasCapacity(doctor.getId(), request.getPreferredAt(), null);
            ensureNoExactScheduleConflict(doctor.getId(), request.getPreferredAt(), null);
        }

        // Check for active consultations if ONLINE_CHAT while locks are held
        if (request.getRequestType() == BookingRequestType.ONLINE_CHAT) {
            bookingRequestRepository.findFirstByPatientIdAndDoctorIdAndHealthProfileIdAndRequestTypeAndStatusInOrderByCreatedAtDescIdDesc(
                patient.getId(),
                doctor.getId(),
                healthProfile.getId(),
                BookingRequestType.ONLINE_CHAT,
                List.of(BookingStatus.PENDING, BookingStatus.APPROVED, BookingStatus.ACTIVE, BookingStatus.RESTRICTED)
            ).ifPresent(activeBooking -> {
                throw new com.medicare.backend.core.exception.DuplicateActiveConsultationException(
                    "Bạn đã có một yêu cầu hoặc phiên tư vấn trực tuyến đang hoạt động với bác sĩ này.",
                    activeBooking.getId(),
                    activeBooking.getStatus()
                );
            });
        }

        ConsultationThread thread = null;
        if (request.getRequestType() == BookingRequestType.ONLINE_CHAT) {
            thread = consultationThreadRepository.findByPatientIdAndDoctorIdAndHealthProfileId(
                            patient.getId(), doctor.getId(), healthProfile.getId())
                    .orElseGet(() -> {
                        ConsultationThread newThread = ConsultationThread.builder()
                                .patient(patient)
                                .doctor(doctor)
                                .healthProfile(healthProfile)
                                .build();
                        return consultationThreadRepository.save(newThread);
                    });
        }

        BookingRequest bookingRequest = BookingRequest.builder()
                .clientRequestId(request.getClientRequestId())
                .requestedFamilyId(request.getFamilyId())
                .patient(patient)
                .doctor(doctor)
                .healthProfile(healthProfile)
                .familyName(familyName)
                .requestType(request.getRequestType())
                .status(BookingStatus.PENDING)
                .note(patientNote)
                .preferredTimeNote(preferredTimeNote)
                .preferredAt(request.getPreferredAt())
                .thread(thread)
                .build();

        BookingRequest saved = bookingRequestRepository.saveAndFlush(bookingRequest);
        notifyBookingCreated(saved);
        return mapToResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookingResponse> getDoctorBookings() {
        String email = AuthenticationContext.requireName();
        User doctor = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        if (doctor.getRole() != Role.DOCTOR && doctor.getRole() != Role.ADMIN) {
            throw new BadRequestException("Tài khoản không có quyền.");
        }
        if (doctor.getRole() == Role.DOCTOR) {
            ensureDoctorIsApproved(doctor);
        }

        List<BookingRequest> requests;
        if (doctor.getRole() == Role.ADMIN) {
            requests = bookingRequestRepository.findAllByOrderByCreatedAtDescIdDesc();
        } else {
            requests = bookingRequestRepository.findAllByDoctorIdOrderByCreatedAtDescIdDesc(doctor.getId());
        }
        Map<Long, DoctorVerification> verificationsByUserId = loadDoctorVerifications(requests);
        return requests.stream()
                .map(request -> mapToResponse(request, verificationsByUserId))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BookingResponse> getDoctorBookingsPage(Pageable pageable) {
        String email = AuthenticationContext.requireName();
        User doctor = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        if (doctor.getRole() != Role.DOCTOR && doctor.getRole() != Role.ADMIN) {
            throw new BadRequestException("Tài khoản không có quyền.");
        }
        if (doctor.getRole() == Role.DOCTOR) {
            ensureDoctorIsApproved(doctor);
        }

        org.springframework.data.domain.Page<BookingRequest> page = doctor.getRole() == Role.ADMIN
                ? bookingRequestRepository.findPageOrderByCreatedAtDescIdDesc(pageable)
                : bookingRequestRepository.findPageByDoctorIdOrderByCreatedAtDescIdDesc(doctor.getId(), pageable);
        Map<Long, DoctorVerification> verificationsByUserId = loadDoctorVerifications(page.getContent());
        return PageResponse.of(page.map(request -> mapToResponse(request, verificationsByUserId)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookingResponse> getPatientBookings() {
        String email = AuthenticationContext.requireName();
        User patient = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        List<BookingRequest> requests = bookingRequestRepository.findAllByPatientIdOrderByCreatedAtDescIdDesc(patient.getId());
        Map<Long, DoctorVerification> verificationsByUserId = loadDoctorVerifications(requests);
        return requests.stream()
                .map(request -> mapToResponse(request, verificationsByUserId))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BookingResponse> getPatientBookingsPage(Pageable pageable) {
        String email = AuthenticationContext.requireName();
        User patient = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        org.springframework.data.domain.Page<BookingRequest> page =
                bookingRequestRepository.findPageByPatientIdOrderByCreatedAtDescIdDesc(patient.getId(), pageable);
        Map<Long, DoctorVerification> verificationsByUserId = loadDoctorVerifications(page.getContent());
        return PageResponse.of(page.map(request -> mapToResponse(request, verificationsByUserId)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConsultationThreadInboxResponse> getConsultationInbox() {
        String email = AuthenticationContext.requireName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        if (user.getRole() == Role.DOCTOR) {
            ensureDoctorIsApproved(user);
        }

        List<ConsultationThread> threads = consultationThreadRepository.findAllByPatientIdOrDoctorId(user.getId(), user.getId());
        return mapConsultationInbox(threads);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ConsultationThreadInboxResponse> getConsultationInboxPage(Pageable pageable) {
        String email = AuthenticationContext.requireName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        if (user.getRole() == Role.DOCTOR) {
            ensureDoctorIsApproved(user);
        }

        org.springframework.data.domain.Page<ConsultationThread> page =
                consultationThreadRepository.findPageByParticipantIdAndBookingStatusIn(
                        user.getId(),
                        BookingRequestType.ONLINE_CHAT,
                        List.of(BookingStatus.APPROVED, BookingStatus.ACTIVE,
                                BookingStatus.COMPLETED, BookingStatus.RESTRICTED),
                        pageable);
        List<ConsultationThreadInboxResponse> content = mapConsultationInbox(page.getContent());
        return PageResponse.of(new org.springframework.data.domain.PageImpl<>(
                content, page.getPageable(), page.getTotalElements()));
    }

    private List<ConsultationThreadInboxResponse> mapConsultationInbox(List<ConsultationThread> threads) {
        List<ConsultationThreadInboxResponse> inbox = new java.util.ArrayList<>();
        List<Long> threadIds = threads.stream()
                .map(ConsultationThread::getId)
                .filter(java.util.Objects::nonNull)
                .toList();
        Map<Long, BookingRequest> latestBookingsByThreadId = new HashMap<>();
        if (!threadIds.isEmpty()) {
            for (BookingRequest booking : bookingRequestRepository
                    .findAllByThreadIdInAndRequestTypeAndStatusInOrderByCreatedAtDescIdDesc(
                            threadIds,
                            BookingRequestType.ONLINE_CHAT,
                            List.of(BookingStatus.APPROVED, BookingStatus.ACTIVE, BookingStatus.COMPLETED, BookingStatus.RESTRICTED)
                    )) {
                if (booking.getThread() != null && booking.getThread().getId() != null) {
                    latestBookingsByThreadId.putIfAbsent(booking.getThread().getId(), booking);
                }
            }
        }

        for (ConsultationThread thread : threads) {
            BookingRequest latestBooking = latestBookingsByThreadId.get(thread.getId());
            if (latestBooking == null) {
                continue;
            }
            inbox.add(ConsultationThreadInboxResponse.builder()
                    .id(thread.getId())
                    .latestBookingId(latestBooking.getId())
                    .patientId(thread.getPatient().getId())
                    .patientFullName(resolvePatientName(latestBooking))
                    .patientAvatarUrl(thread.getPatient().getAvatarUrl())
                    .doctorId(thread.getDoctor().getId())
                    .doctorFullName(resolveDoctorName(thread.getDoctor()))
                    .doctorAvatarUrl(thread.getDoctor().getAvatarUrl())
                    .status(latestBooking.getStatus())
                    .build());
        }

        return inbox;
    }

    @Override
    @Transactional
    public BookingResponse approveBooking(Long id) {
        requirePositiveBookingId(id);
        BookingRequest request = getBookingForTriage(id);

        if (request.getRequestType() == BookingRequestType.OFFLINE_CLINIC) {
            throw new BadRequestException("Lịch khám trực tiếp bắt buộc phải được xác nhận với thời gian cụ thể (sử dụng confirmSchedule).");
        }

        // Guard only against an active session for this patient, doctor, and health profile.
        if (request.getRequestType() == BookingRequestType.ONLINE_CHAT) {
            bookingRequestRepository.findFirstByPatientIdAndDoctorIdAndHealthProfileIdAndRequestTypeAndStatusInOrderByCreatedAtDescIdDesc(
                request.getPatient().getId(),
                request.getDoctor().getId(),
                request.getHealthProfile() == null ? null : request.getHealthProfile().getId(),
                BookingRequestType.ONLINE_CHAT,
                List.of(BookingStatus.APPROVED, BookingStatus.ACTIVE, BookingStatus.RESTRICTED)
            ).ifPresent(existing -> {
                if (!existing.getId().equals(id)) {
                    throw new BadRequestException(
                        "Bệnh nhân này đã có một phiên tư vấn trực tuyến đang hoạt động. Vui lòng đóng phiên cũ trước khi chấp nhận yêu cầu mới."
                    );
                }
            });
        }

        request.setStatus(BookingStatus.APPROVED);
        BookingRequest saved = bookingRequestRepository.save(request);
        notifyPatient(
                saved,
                "Yêu cầu tư vấn đã được chấp nhận",
                "Bác sĩ " + resolveDoctorName(saved.getDoctor()) + " đã chấp nhận yêu cầu tư vấn trực tuyến của bạn."
        );
        return mapToResponse(saved);
    }

    @Override
    @Transactional
    public BookingResponse confirmSchedule(Long bookingId, ConfirmBookingScheduleRequest requestPayload) {
        requirePositiveBookingId(bookingId);
        if (requestPayload == null) {
            throw new BadRequestException("Schedule confirmation request is required");
        }
        String confirmedLocation = trimToNull(requestPayload.getConfirmedLocation());
        String confirmedNote = trimToNull(requestPayload.getConfirmedNote());
        if (confirmedLocation != null && confirmedLocation.length() > MAX_CONFIRMED_LOCATION_LENGTH) {
            throw new BadRequestException("Confirmed location must be at most 300 characters");
        }
        if (confirmedNote != null && confirmedNote.length() > MAX_CONFIRMED_NOTE_LENGTH) {
            throw new BadRequestException("Confirmed note must be at most 2000 characters");
        }

        User currentUser = familySecurityUtil.getCurrentUser();
        BookingRequest booking = getBookingForDoctorAction(bookingId, currentUser);

        if (booking.getStatus() == BookingStatus.REJECTED
                || booking.getStatus() == BookingStatus.CANCELLED
                || booking.getStatus() == BookingStatus.COMPLETED
                || booking.getStatus() == BookingStatus.ACTIVE
                || booking.getStatus() == BookingStatus.RESTRICTED) {
            throw new BadRequestException("Không thể xác nhận lịch cho yêu cầu hiện tại");
        }
        if (requestPayload.getScheduledAt() == null) {
            throw new BadRequestException("scheduledAt is required");
        }
        if (requestPayload.getScheduledAt().isBefore(Instant.now())) {
            throw new BadRequestException("Thời gian hẹn không được ở quá khứ");
        }
        if (booking.getRescheduleRequestedAt() != null
                && !booking.getRescheduleRequestedAt().equals(requestPayload.getScheduledAt())) {
            throw new BadRequestException("Bác sĩ cần xác nhận đúng thời gian bệnh nhân đã đề nghị.");
        }
        if (booking.getRequestType() == BookingRequestType.OFFLINE_CLINIC && confirmedLocation == null) {
            throw new BadRequestException("Khám trực tiếp cần có địa điểm hoặc phòng khám");
        }

        // Deterministic ordered lock for patient + doctor
        List<Long> orderedUserIds = java.util.stream.Stream.of(booking.getPatient().getId(), booking.getDoctor().getId())
                .distinct()
                .sorted()
                .toList();
        userRepository.findAllByIdInOrderByIdAscForUpdate(orderedUserIds);

        ensureNoExactScheduleConflict(
                booking.getDoctor().getId(), requestPayload.getScheduledAt(), booking.getId());
        if (booking.getRequestType() == BookingRequestType.OFFLINE_CLINIC) {
            validateCapacityConfiguration();
            ensureShiftHasCapacity(booking.getDoctor().getId(), requestPayload.getScheduledAt(), booking.getId());
            assignQueueNumber(booking, requestPayload.getScheduledAt());
        }

        // Apply same guard as approveBooking for ONLINE_CHAT
        if (booking.getRequestType() == BookingRequestType.ONLINE_CHAT) {
            bookingRequestRepository.findFirstByPatientIdAndDoctorIdAndHealthProfileIdAndRequestTypeAndStatusInOrderByCreatedAtDescIdDesc(
                booking.getPatient().getId(),
                booking.getDoctor().getId(),
                booking.getHealthProfile() == null ? null : booking.getHealthProfile().getId(),
                BookingRequestType.ONLINE_CHAT,
                List.of(BookingStatus.APPROVED, BookingStatus.ACTIVE, BookingStatus.RESTRICTED)
            ).ifPresent(existing -> {
                if (!existing.getId().equals(bookingId)) {
                    throw new BadRequestException(
                        "Bệnh nhân này đã có một phiên tư vấn trực tuyến đang hoạt động. Vui lòng đóng phiên cũ trước khi xác nhận lịch mới."
                    );
                }
            });
        }

        booking.setStatus(BookingStatus.APPROVED);
        booking.setScheduledAt(requestPayload.getScheduledAt());
        booking.setRescheduleRequestedAt(null);
        booking.setRescheduleDeclineReason(null);
        booking.setConfirmedLocation(confirmedLocation);
        booking.setConfirmedNote(confirmedNote);
        booking.setRejectReason(null);
        booking.setCancellationReason(null);

        Appointment appointment = booking.getAppointment();
        if (appointment == null) {
            appointment = Appointment.builder()
                    .healthProfile(booking.getHealthProfile())
                    .build();
        }

        appointment.setHealthProfile(booking.getHealthProfile());
        appointment.setDoctorName(resolveDoctorName(booking.getDoctor()));
        appointment.setHospitalName(resolveHospitalName(booking));
        appointment.setAddress(confirmedLocation);
        appointment.setAppointmentDate(requestPayload.getScheduledAt());
        appointment.setNotes(buildAppointmentNotes(booking, requestPayload));
        appointment.setStatus(AppointmentStatus.SCHEDULED);
        appointment.setReminderSent(false);

        booking.setAppointment(appointmentRepository.save(appointment));
        BookingRequest saved = bookingRequestRepository.save(booking);
        notifyPatient(
                saved,
                "Lịch khám đã được xác nhận",
                "Bác sĩ " + resolveDoctorName(saved.getDoctor()) + " đã xác nhận lịch hẹn của bạn."
        );
        return mapToResponse(saved);
    }

    @Override
    @Transactional
    public BookingResponse requestReschedule(Long bookingId, RescheduleBookingRequest payload) {
        requirePositiveBookingId(bookingId);
        if (payload == null || payload.getScheduledAt() == null) {
            throw new BadRequestException("scheduledAt is required");
        }
        Instant proposedAt = payload.getScheduledAt();
        if (!proposedAt.isAfter(Instant.now())) {
            throw new BadRequestException("scheduledAt must be in the future");
        }

        String email = AuthenticationContext.requireName();
        User currentUser = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));
        BookingRequest booking = bookingRequestRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("BookingRequest", "id", bookingId.toString()));
        if (!booking.getPatient().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("Chỉ người đặt lịch mới có thể đề nghị đổi lịch.");
        }
        if (booking.getStatus() != BookingStatus.APPROVED) {
            throw new BadRequestException("Chỉ có thể đề nghị đổi lịch đã được xác nhận.");
        }

        List<Long> orderedUserIds = java.util.stream.Stream.of(booking.getPatient().getId(), booking.getDoctor().getId())
                .distinct().sorted().toList();
        userRepository.findAllByIdInOrderByIdAscForUpdate(orderedUserIds);
        if (booking.getRequestType() == BookingRequestType.OFFLINE_CLINIC) {
            validateCapacityConfiguration();
            ensureShiftHasCapacity(booking.getDoctor().getId(), proposedAt, booking.getId());
        }
        ensureNoExactScheduleConflict(booking.getDoctor().getId(), proposedAt, booking.getId());

        booking.setRescheduleRequestedAt(proposedAt);
        booking.setRescheduleDeclineReason(null);
        BookingRequest saved = bookingRequestRepository.save(booking);
        notifyDoctor(saved,
                "Có đề nghị đổi lịch",
                "Bệnh nhân đã đề nghị đổi thời gian lịch hẹn. Vui lòng xem và phản hồi.");
        return mapToResponse(saved);
    }

    @Override
    @Transactional
    public BookingResponse declineReschedule(Long bookingId, DeclineRescheduleRequest payload) {
        requirePositiveBookingId(bookingId);
        if (payload == null) {
            throw new BadRequestException("Decline request is required");
        }
        String reason = trimToNull(payload.getReason());
        if (reason == null) {
            throw new BadRequestException("reason is required");
        }
        if (reason.length() > MAX_REJECTION_REASON_LENGTH) {
            throw new BadRequestException("reason must be at most 2000 characters");
        }

        User currentUser = familySecurityUtil.getCurrentUser();
        if (currentUser.getRole() != Role.DOCTOR) {
            throw new AccessDeniedException("Chỉ bác sĩ phụ trách mới có thể từ chối đề nghị đổi lịch.");
        }
        ensureDoctorIsApproved(currentUser);
        BookingRequest booking = bookingRequestRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("BookingRequest", "id", bookingId.toString()));
        if (!booking.getDoctor().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("Bạn không phụ trách yêu cầu đặt lịch này");
        }
        if (booking.getStatus() != BookingStatus.APPROVED || booking.getRescheduleRequestedAt() == null) {
            throw new BadRequestException("Không có đề nghị đổi lịch đang chờ xử lý.");
        }

        booking.setRescheduleRequestedAt(null);
        booking.setRescheduleDeclineReason(reason);
        BookingRequest saved = bookingRequestRepository.save(booking);
        notifyPatient(saved,
                "Đề nghị đổi lịch đã bị từ chối",
                "Bác sĩ đã từ chối đề nghị đổi lịch: " + reason);
        return mapToResponse(saved);
    }

    @Override
    @Transactional
    public BookingResponse rejectBooking(Long id, RejectBookingRequest payload) {
        requirePositiveBookingId(id);
        if (payload == null) {
            throw new BadRequestException("Rejection request is required");
        }
        String rejectionReason = trimToNull(payload.getRejectionReason());
        if (rejectionReason == null) {
            throw new BadRequestException("rejectionReason is required");
        }
        if (rejectionReason.length() > MAX_REJECTION_REASON_LENGTH) {
            throw new BadRequestException("Rejection reason must be at most 2000 characters");
        }

        BookingRequest request = getBookingForTriage(id);
        request.setStatus(BookingStatus.REJECTED);
        request.setRejectReason(rejectionReason);
        request.setScheduledAt(null);
        request.setConfirmedLocation(null);
        request.setConfirmedNote(null);
        
        if (request.getAppointment() != null) {
            Appointment appointment = request.getAppointment();
            appointment.setStatus(AppointmentStatus.CANCELLED);
            appointmentRepository.save(appointment);
        }

        BookingRequest saved = bookingRequestRepository.save(request);
        notifyPatient(
                saved,
                "Yêu cầu đặt lịch bị từ chối",
                "Bác sĩ " + resolveDoctorName(saved.getDoctor()) + " đã từ chối yêu cầu đặt lịch của bạn."
        );
        return mapToResponse(saved);
    }

    @Override
    @Transactional
    public BookingResponse cancelBooking(Long bookingId, CancelBookingRequest request) {
        requirePositiveBookingId(bookingId);
        if (request == null) {
            throw new BadRequestException("Cancellation request is required");
        }
        String cancellationReason = trimToNull(request.getCancellationReason());
        if (cancellationReason != null && cancellationReason.length() > MAX_CANCELLATION_REASON_LENGTH) {
            throw new BadRequestException("Cancellation reason must be at most 2000 characters");
        }
        User currentUser = familySecurityUtil.getCurrentUser();
        BookingRequest booking = bookingRequestRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("BookingRequest", "id", bookingId.toString()));

        boolean canCancel = currentUser.getRole() == Role.ADMIN
                || booking.getPatient().getId().equals(currentUser.getId())
                || (currentUser.getRole() == Role.DOCTOR && booking.getDoctor().getId().equals(currentUser.getId()));
        if (!canCancel) {
            throw new AccessDeniedException("Bạn không có quyền hủy yêu cầu này");
        }

        if (booking.getStatus() == BookingStatus.COMPLETED
                || booking.getStatus() == BookingStatus.REJECTED) {
            throw new BadRequestException("Không thể hủy yêu cầu đã kết thúc");
        }
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            return mapToResponse(booking);
        }

        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancellationReason(cancellationReason);
        booking.setRescheduleRequestedAt(null);
        clearQueueAssignment(booking);

        if (booking.getAppointment() != null) {
            Appointment appointment = booking.getAppointment();
            appointment.setStatus(AppointmentStatus.CANCELLED);
            appointmentRepository.save(appointment);
        }

        BookingRequest saved = bookingRequestRepository.save(booking);
        notifyBookingCancelled(saved, currentUser);
        return mapToResponse(saved);
    }

    @Override
    @Transactional
    public BookingResponse completeConsultation(Long id) {
        requirePositiveBookingId(id);
        String email = AuthenticationContext.requireName();
        User doctor = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));
        ensureDoctorIsApproved(doctor);

        BookingRequest request = bookingRequestRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("BookingRequest", "id", id.toString()));

        if (!request.getDoctor().getId().equals(doctor.getId())) {
            throw new BadRequestException("Bạn không có quyền kết thúc phiên này.");
        }

        if (request.getStatus() != BookingStatus.APPROVED
                && request.getStatus() != BookingStatus.ACTIVE
                && request.getStatus() != BookingStatus.RESTRICTED) {
            throw new BadRequestException("Chỉ có thể hoàn tất phiên tư vấn đã được xác nhận hoặc đang hoạt động.");
        }

        if (request.getRequestType() == BookingRequestType.OFFLINE_CLINIC
                && (request.getScheduledAt() == null || request.getScheduledAt().isAfter(Instant.now()))) {
            throw new BadRequestException("Chưa tới giờ khám trực tiếp.");
        }
        request.setStatus(BookingStatus.COMPLETED);
        request.setRescheduleRequestedAt(null);
        
        if (request.getAppointment() != null) {
            Appointment appointment = request.getAppointment();
            appointment.setStatus(AppointmentStatus.COMPLETED);
            appointmentRepository.save(appointment);
        }
        
        BookingRequest saved = bookingRequestRepository.save(request);
        notifyPatient(
                saved,
                "Phiên tư vấn đã hoàn tất",
                "Bác sĩ " + resolveDoctorName(saved.getDoctor()) + " đã đánh dấu phiên tư vấn là hoàn tất."
        );
        return mapToResponse(saved);
    }

    @Override
    @Transactional
    public BookingResponse restrictMessaging(Long id) {
        requirePositiveBookingId(id);
        String email = AuthenticationContext.requireName();
        User doctor = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));
        ensureDoctorIsApproved(doctor);

        BookingRequest request = bookingRequestRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("BookingRequest", "id", id.toString()));

        if (!request.getDoctor().getId().equals(doctor.getId())) {
            throw new BadRequestException("Bạn không có quyền hạn chế phiên tư vấn này.");
        }

        if (request.getStatus() != BookingStatus.APPROVED && request.getStatus() != BookingStatus.ACTIVE) {
            throw new BadRequestException("Chỉ có thể hạn chế nhắn tin khi phiên đang hoạt động.");
        }

        request.setStatus(BookingStatus.RESTRICTED);
        BookingRequest saved = bookingRequestRepository.save(request);
        notifyPatient(
                saved,
                "Phiên tư vấn bị hạn chế nhắn tin",
                "Bác sĩ " + resolveDoctorName(saved.getDoctor()) + " đã tạm hạn chế nhắn tin trong phiên tư vấn."
        );
        return mapToResponse(saved);
    }

    @Override
    @Transactional
    public BookingResponse unrestrictMessaging(Long id) {
        requirePositiveBookingId(id);
        String email = AuthenticationContext.requireName();
        User doctor = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));
        ensureDoctorIsApproved(doctor);

        BookingRequest request = bookingRequestRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("BookingRequest", "id", id.toString()));

        if (!request.getDoctor().getId().equals(doctor.getId())) {
            throw new BadRequestException("Bạn không có quyền hủy hạn chế phiên tư vấn này.");
        }

        if (request.getStatus() != BookingStatus.RESTRICTED) {
            throw new BadRequestException("Chỉ có thể hủy hạn chế khi phiên đang bị hạn chế.");
        }

        request.setStatus(BookingStatus.ACTIVE);
        BookingRequest saved = bookingRequestRepository.save(request);
        notifyPatient(
                saved,
                "Phiên tư vấn đã mở lại nhắn tin",
                "Bác sĩ " + resolveDoctorName(saved.getDoctor()) + " đã mở lại nhắn tin trong phiên tư vấn."
        );
        return mapToResponse(saved);
    }

    private void requirePositiveBookingId(Long bookingId) {
        if (bookingId == null || bookingId <= 0) {
            throw new BadRequestException("Booking id must be positive");
        }
    }

    private BookingRequest getBookingForTriage(Long bookingId) {
        String email = AuthenticationContext.requireName();
        User doctor = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));
        ensureDoctorIsApproved(doctor);

        BookingRequest request = bookingRequestRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("BookingRequest", "id", bookingId.toString()));

        if (!request.getDoctor().getId().equals(doctor.getId())) {
            throw new BadRequestException("Bạn không có quyền xử lý yêu cầu này.");
        }

        if (request.getStatus() != BookingStatus.PENDING) {
            throw new BadRequestException("Chỉ có thể xử lý các yêu cầu đang chờ (PENDING).");
        }

        return request;
    }

    private BookingRequest getBookingForDoctorAction(Long bookingId, User currentUser) {
        if (currentUser.getRole() != Role.DOCTOR && currentUser.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Chỉ bác sĩ mới có thể xử lý yêu cầu đặt lịch");
        }
        if (currentUser.getRole() == Role.DOCTOR) {
            ensureDoctorIsApproved(currentUser);
        }

        BookingRequest booking = bookingRequestRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("BookingRequest", "id", bookingId.toString()));

        if (currentUser.getRole() == Role.DOCTOR && !booking.getDoctor().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("Bạn không phụ trách yêu cầu đặt lịch này");
        }

        return booking;
    }

    @Override
    @Transactional
    public ConsultationThreadResponse provisionConsultationThread(Long bookingId) {
        requirePositiveBookingId(bookingId);
        String email = AuthenticationContext.requireName();
        User currentUser = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        if (currentUser.getRole() == Role.DOCTOR) {
            ensureDoctorIsApproved(currentUser);
        }

        BookingRequest request = bookingRequestRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("BookingRequest", "id", bookingId.toString()));

        if (!request.getPatient().getId().equals(currentUser.getId()) && !request.getDoctor().getId().equals(currentUser.getId())) {
            throw new BadRequestException("Bạn không có quyền truy cập phòng tư vấn này.");
        }

        if (request.getRequestType() != BookingRequestType.ONLINE_CHAT) {
            throw new BadRequestException("Phòng tư vấn chỉ khả dụng cho yêu cầu tư vấn trực tuyến.");
        }

        boolean isPatient = request.getPatient().getId().equals(currentUser.getId());
        if (isPatient && request.getHealthProfile() != null) {
            if (request.getHealthProfile().getDeletedAt() != null) {
                throw new AccessDeniedException("Hồ sơ sức khỏe này không còn khả dụng");
            }
            familySecurityUtil.checkCanReadHealthProfile(request.getHealthProfile(), currentUser);
        }

        if (request.getStatus() != BookingStatus.APPROVED
                && request.getStatus() != BookingStatus.ACTIVE
                && request.getStatus() != BookingStatus.COMPLETED
                && request.getStatus() != BookingStatus.RESTRICTED
                && !(isPatient && request.getStatus() == BookingStatus.CANCELLED)) {
            throw new BadRequestException("Phòng tư vấn không khả dụng với trạng thái này.");
        }

        ConsultationThread thread = request.getThread();
        if (thread == null) {
            throw new BadRequestException("Yêu cầu tư vấn chưa có phòng chat. Vui lòng thử lại sau.");
        }

        return ConsultationThreadResponse.builder()
                .id(thread.getId())
                .bookingRequestId(request.getId())
                .patientId(request.getPatient().getId())
                .patientFullName(resolvePatientName(request))
                .patientAvatarUrl(request.getPatient().getAvatarUrl())
                .doctorId(request.getDoctor().getId())
                .doctorFullName(resolveDoctorName(request.getDoctor()))
                .doctorAvatarUrl(request.getDoctor().getAvatarUrl())
                .status(request.getStatus())
                .readOnly((request.getStatus() != BookingStatus.APPROVED
                        && request.getStatus() != BookingStatus.ACTIVE)
                        || !doctorCredentialPolicy.isEligibleDoctor(request.getDoctor()))
                .build();
    }

    private void notifyBookingCreated(BookingRequest booking) {
        String requestLabel = booking.getRequestType() == BookingRequestType.ONLINE_CHAT
                ? "tư vấn trực tuyến"
                : "khám trực tiếp";
        notificationService.createNotificationForUser(
                booking.getDoctor(),
                "Có yêu cầu " + requestLabel + " mới",
                "Mở yêu cầu để xem hồ sơ và người liên hệ.",
                NotificationType.APPOINTMENT,
                "BOOKING_REQUEST",
                booking.getId()
        );
    }

    private void notifyPatient(BookingRequest booking, String title, String message) {
        notificationService.createNotificationForUser(
                booking.getPatient(),
                title,
                message,
                NotificationType.APPOINTMENT,
                "BOOKING_REQUEST",
                booking.getId()
        );
    }

    private void notifyDoctor(BookingRequest booking, String title, String message) {
        notificationService.createNotificationForUser(
                booking.getDoctor(),
                title,
                message,
                NotificationType.APPOINTMENT,
                "BOOKING_REQUEST",
                booking.getId()
        );
    }

    private void notifyBookingCancelled(BookingRequest booking, User actor) {
        boolean cancelledByPatient = booking.getPatient().getId().equals(actor.getId());
        if (cancelledByPatient) {
            notifyDoctor(
                    booking,
                    "Bệnh nhân đã hủy lịch",
                    "Người đặt đã hủy lịch. Mở yêu cầu để xem chi tiết."
            );
            return;
        }

        notifyPatient(
                booking,
                "Yêu cầu đặt lịch đã bị hủy",
                "Yêu cầu đặt lịch với bác sĩ " + resolveDoctorName(booking.getDoctor()) + " đã bị hủy."
        );
    }

    private DoctorSummaryResponse toDoctorSummary(DoctorVerification verification) {
        User user = verification.getUser();
        return DoctorSummaryResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .avatarUrl(user.getAvatarUrl())
                .certificationNumber(maskCertificationNumber(verification.getCertificationNumber()))
                .specialty(verification.getSpecialty())
                .hospitalName(verification.getHospitalName())
                .documentUrl(null)
                .approvedAt(verification.getUpdatedAt())
                .build();
    }

    private void ensureDoctorIsApproved(User doctor) {
        if (doctor.getRole() != Role.DOCTOR) {
            throw new AccessDeniedException("Chỉ bác sĩ mới có thể thao tác trong khu vực phòng khám");
        }
        if (!Boolean.TRUE.equals(doctor.getIsActive())) {
            throw new AccessDeniedException("Tài khoản bác sĩ đã bị khóa");
        }
        boolean approved = doctorVerificationRepository.existsByUserIdAndStatus(
                doctor.getId(), VerificationStatus.APPROVED);
        if (!approved || !doctorCredentialPolicy.isEligibleDoctor(doctor)) {
            throw new AccessDeniedException("Hồ sơ bác sĩ chưa được phê duyệt hoặc đã bị thu hồi");
        }
    }

    private Map<Long, DoctorVerification> loadDoctorVerifications(List<BookingRequest> requests) {
        List<Long> doctorIds = requests.stream()
                .map(BookingRequest::getDoctor)
                .filter(java.util.Objects::nonNull)
                .map(User::getId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        if (doctorIds.isEmpty()) {
            return Map.of();
        }
        return doctorVerificationRepository.findAllByUserIdIn(doctorIds).stream()
                .filter(verification -> verification.getUser() != null && verification.getUser().getId() != null)
                .collect(Collectors.toMap(
                        verification -> verification.getUser().getId(),
                        verification -> verification,
                        (first, ignored) -> first
                ));
    }

    private BookingResponse mapToResponse(BookingRequest request) {
        return mapToResponse(request, null);
    }

    private BookingResponse mapToResponse(BookingRequest request, Map<Long, DoctorVerification> preloadedVerifications) {
        DoctorVerification verification = preloadedVerifications == null
                ? doctorVerificationRepository.findByUserId(request.getDoctor().getId()).orElse(null)
                : preloadedVerifications.get(request.getDoctor().getId());
        return BookingResponse.builder()
                .id(request.getId())
                .patientId(request.getPatient().getId())
                .patientFullName(resolvePatientName(request))
                .contactFullName(resolveContactName(request))
                .patientAvatarUrl(request.getPatient().getAvatarUrl())
                .doctorId(request.getDoctor().getId())
                .doctorFullName(resolveDoctorName(request.getDoctor()))
                .doctorAvatarUrl(request.getDoctor().getAvatarUrl())
                .doctorSpecialty(verification != null ? verification.getSpecialty() : null)
                .doctorHospitalName(verification != null ? verification.getHospitalName() : null)
                .healthProfileId(request.getHealthProfile() != null ? request.getHealthProfile().getId() : null)
                .healthProfileName(request.getHealthProfile() != null ? request.getHealthProfile().getFullName() : null)
                .familyName(request.getFamilyName() != null
                        ? request.getFamilyName()
                        : request.getHealthProfile() != null && request.getHealthProfile().getFamily() != null
                                ? request.getHealthProfile().getFamily().getName()
                                : null)
                .requestType(request.getRequestType())
                .status(request.getStatus())
                .note(request.getNote())
                .preferredTimeNote(request.getPreferredTimeNote())
                .preferredAt(request.getPreferredAt())
                .rejectReason(request.getRejectReason())
                .scheduledAt(request.getScheduledAt())
                .rescheduleRequestedAt(request.getRescheduleRequestedAt())
                .rescheduleDeclineReason(request.getRescheduleDeclineReason())
                .queueNumber(request.getQueueNumber())
                .confirmedLocation(request.getConfirmedLocation())
                .confirmedNote(request.getConfirmedNote())
                .cancellationReason(request.getCancellationReason())
                .appointmentId(request.getAppointment() != null ? request.getAppointment().getId() : null)
                .appointmentStatus(request.getAppointment() != null ? request.getAppointment().getStatus().name() : null)
                .createdAt(request.getCreatedAt())
                .updatedAt(request.getUpdatedAt())
                .build();
    }

    private void validateCapacityConfiguration() {
        if (capacityPerShift <= 0) {
            throw new IllegalStateException("medicare.booking.capacity-per-shift must be positive");
        }
    }

    private void ensureShiftHasCapacity(Long doctorId, Instant scheduledAt, Long excludedBookingId) {
        ShiftWindow window = shiftWindow(scheduledAt);
        long confirmedCount = excludedBookingId == null
                ? bookingRequestRepository
                        .countByDoctorIdAndRequestTypeAndStatusInAndScheduledAtGreaterThanEqualAndScheduledAtLessThan(
                                doctorId, BookingRequestType.OFFLINE_CLINIC, CAPACITY_BOOKING_STATUSES,
                                window.startInclusive(), window.endExclusive())
                : bookingRequestRepository
                        .countByDoctorIdAndRequestTypeAndStatusInAndScheduledAtGreaterThanEqualAndScheduledAtLessThanAndIdNot(
                                doctorId, BookingRequestType.OFFLINE_CLINIC, CAPACITY_BOOKING_STATUSES,
                                window.startInclusive(), window.endExclusive(), excludedBookingId);
        if (confirmedCount >= capacityPerShift) {
            throw new BadRequestException("Ca khám đã đủ sức chứa. Vui lòng chọn ngày hoặc ca khác.");
        }
    }

    private void ensureNoExactScheduleConflict(Long doctorId, Instant scheduledAt, Long excludedBookingId) {
        boolean hasConflict = excludedBookingId == null
                ? bookingRequestRepository.existsByDoctorIdAndScheduledAtAndStatusIn(
                        doctorId, scheduledAt, EXACT_SLOT_BOOKING_STATUSES)
                : bookingRequestRepository.existsByDoctorIdAndScheduledAtAndStatusInAndIdNot(
                        doctorId, scheduledAt, EXACT_SLOT_BOOKING_STATUSES, excludedBookingId);
        if (hasConflict) {
            throw new BadRequestException("Bác sĩ đã có lịch hẹn khác vào thời gian này.");
        }
    }

    private void assignQueueNumber(BookingRequest booking, Instant scheduledAt) {
        ShiftWindow target = shiftWindow(scheduledAt);
        if (booking.getQueueNumber() != null
                && booking.getQueueDate() != null
                && booking.getQueueDate().equals(target.date())
                && target.shift().equals(booking.getQueueShift())) {
            return;
        }

        Long bookingId = booking.getId() == null ? -1L : booking.getId();
        Set<Integer> assigned = new HashSet<>(bookingRequestRepository.findAssignedQueueNumbers(
                booking.getDoctor().getId(), target.date(), target.shift(), CAPACITY_BOOKING_STATUSES, bookingId));
        int nextNumber = 1;
        while (nextNumber <= capacityPerShift && assigned.contains(nextNumber)) {
            nextNumber++;
        }
        if (nextNumber > capacityPerShift) {
            throw new BadRequestException("Ca khám đã đủ số thứ tự. Vui lòng chọn ca khác.");
        }
        booking.setQueueNumber(nextNumber);
        booking.setQueueDate(target.date());
        booking.setQueueShift(target.shift());
    }

    private ShiftWindow shiftWindow(Instant scheduledAt) {
        LocalDateTime localDateTime = LocalDateTime.ofInstant(scheduledAt, BUSINESS_ZONE);
        LocalDate date = localDateTime.toLocalDate();
        boolean morning = localDateTime.toLocalTime().isBefore(AFTERNOON_START);
        Instant start = (morning ? date.atStartOfDay() : date.atTime(AFTERNOON_START))
                .atZone(BUSINESS_ZONE).toInstant();
        Instant end = (morning ? date.atTime(AFTERNOON_START) : date.plusDays(1).atStartOfDay())
                .atZone(BUSINESS_ZONE).toInstant();
        return new ShiftWindow(date, morning ? "MORNING" : "AFTERNOON", start, end);
    }

    private void clearQueueAssignment(BookingRequest booking) {
        booking.setQueueNumber(null);
        booking.setQueueDate(null);
        booking.setQueueShift(null);
    }

    private record ShiftWindow(LocalDate date, String shift, Instant startInclusive, Instant endExclusive) {}

    private String buildAppointmentNotes(BookingRequest booking, ConfirmBookingScheduleRequest request) {
        StringBuilder builder = new StringBuilder();
        if (booking.getRequestType() == BookingRequestType.ONLINE_CHAT) {
            builder.append("Lịch tư vấn trực tuyến");
        } else {
            builder.append("Lịch khám trực tiếp");
        }
        if (booking.getNote() != null && !booking.getNote().isBlank()) {
            builder.append(" | Nhu cầu: ").append(booking.getNote().trim());
        }
        if (request.getConfirmedNote() != null && !request.getConfirmedNote().isBlank()) {
            builder.append(" | Ghi chú bác sĩ: ").append(request.getConfirmedNote().trim());
        }
        return builder.toString();
    }

    private String resolveHospitalName(BookingRequest booking) {
        DoctorVerification verification = doctorVerificationRepository.findByUserId(booking.getDoctor().getId()).orElse(null);
        if (booking.getRequestType() == BookingRequestType.ONLINE_CHAT) {
            return "Tư vấn trực tuyến";
        }
        if (booking.getConfirmedLocation() != null && !booking.getConfirmedLocation().isBlank()) {
            return booking.getConfirmedLocation().trim();
        }
        if (verification != null && verification.getHospitalName() != null && !verification.getHospitalName().isBlank()) {
            return verification.getHospitalName().trim();
        }
        return "Lịch khám bác sĩ";
    }

    private String resolveDoctorName(User user) {
        if (user.getFullName() != null && !user.getFullName().isBlank()) {
            return user.getFullName().trim();
        }
        return user.getEmail();
    }

    private String resolvePatientName(BookingRequest booking) {
        if (booking.getHealthProfile() != null) {
            String profileName = booking.getHealthProfile().getFullName();
            if (profileName != null && !profileName.isBlank()) {
                return profileName.trim();
            }
        }
        if (booking.getPatient().getFullName() != null && !booking.getPatient().getFullName().isBlank()) {
            return booking.getPatient().getFullName().trim();
        }
        return booking.getPatient().getEmail();
    }

    private String resolveContactName(BookingRequest booking) {
        String contactName = booking.getPatient().getFullName();
        return contactName != null && !contactName.isBlank() ? contactName.trim() : null;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String maskCertificationNumber(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() <= 4) {
            return "*".repeat(trimmed.length());
        }
        return "*".repeat(trimmed.length() - 4) + trimmed.substring(trimmed.length() - 4);
    }
}
