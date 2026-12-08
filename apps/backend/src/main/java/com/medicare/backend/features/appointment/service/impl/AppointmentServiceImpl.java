package com.medicare.backend.features.appointment.service.impl;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.appointment.dto.request.AppointmentCreateRequest;
import com.medicare.backend.features.appointment.dto.request.AppointmentMemberRequest;
import com.medicare.backend.features.appointment.dto.request.AppointmentNotesRequest;
import com.medicare.backend.features.appointment.dto.request.AppointmentUpdateRequest;
import com.medicare.backend.features.appointment.dto.response.AppointmentResponse;
import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.appointment.mapper.AppointmentMapper;
import com.medicare.backend.features.appointment.repository.AppointmentRepository;
import com.medicare.backend.features.appointment.service.AppointmentService;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.repository.BookingRequestRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.healthprofile.repository.HealthProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AppointmentServiceImpl implements AppointmentService {

    private static final int MAX_DOCTOR_NAME_LENGTH = 200;
    private static final int MAX_HOSPITAL_NAME_LENGTH = 200;
    private static final int MAX_ADDRESS_LENGTH = 500;
    private static final int MAX_APPOINTMENT_NOTE_LENGTH = 2000;
    private static final int MAX_RESULT_NOTE_LENGTH = 4000;

    private final AppointmentRepository appointmentRepository;
    private final HealthProfileRepository healthProfileRepository;
    private final AppointmentMapper appointmentMapper;
    private final FamilySecurityUtil familySecurityUtil;
    private final BookingRequestRepository bookingRequestRepository;
    private final DoctorCredentialPolicy doctorCredentialPolicy;

    @Override
    @Transactional
    public AppointmentResponse createAppointment(AppointmentCreateRequest request) {
        if (request == null) {
            throw new BadRequestException("Appointment request is required");
        }
        requirePositiveHealthProfileId(request.getHealthProfileId());
        validateAppointmentTextLengths(request.getDoctorName(), request.getHospitalName(), request.getAddress(), request.getNotes());

        familySecurityUtil.checkCanWriteHealthProfile(request.getHealthProfileId());
        validateCreateAppointmentDate(request.getAppointmentDate());

        HealthProfile healthProfile = healthProfileRepository.findByIdAndDeletedAtIsNull(request.getHealthProfileId())
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "id", request.getHealthProfileId().toString()));

        Appointment appointment = Appointment.builder()
                .healthProfile(healthProfile)
                .doctorName(normalizeOptionalText(request.getDoctorName()))
                .hospitalName(normalizeOptionalText(request.getHospitalName()))
                .address(normalizeOptionalText(request.getAddress()))
                .appointmentDate(request.getAppointmentDate())
                .notes(normalizeOptionalText(request.getNotes()))
                .build();

        Appointment saved = appointmentRepository.save(appointment);
        return appointmentMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppointmentResponse> getProfileAppointments(Long profileId) {
        familySecurityUtil.checkCanReadHealthProfile(profileId);

        List<Appointment> appointments = appointmentRepository.findByHealthProfileIdOrderByAppointmentDateDescIdDesc(profileId);
        return appointments.stream()
                .map(appointmentMapper::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AppointmentResponse> getProfileAppointmentsPage(Long profileId, Pageable pageable) {
        familySecurityUtil.checkCanReadHealthProfile(profileId);

        return PageResponse.of(appointmentRepository.findPageByHealthProfileId(profileId, pageable)
                .map(appointmentMapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppointmentResponse> getUpcomingAppointments(Long profileId) {
        familySecurityUtil.checkCanReadHealthProfile(profileId);

        List<Appointment> appointments = appointmentRepository
                .findByHealthProfileIdAndStatusAndAppointmentDateAfterOrderByAppointmentDateAscIdAsc(
                        profileId, AppointmentStatus.SCHEDULED, Instant.now());
        return appointments.stream()
                .map(appointmentMapper::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AppointmentResponse> getUpcomingAppointmentsPage(Long profileId, Pageable pageable) {
        familySecurityUtil.checkCanReadHealthProfile(profileId);
        Instant now = Instant.now();

        return PageResponse.of(appointmentRepository
                .findUpcomingPageByHealthProfileIdAndStatusAndAppointmentDateAfter(
                        profileId, AppointmentStatus.SCHEDULED, now, pageable)
                .map(appointmentMapper::toResponse));
    }

    @Override
    @Transactional
    public AppointmentResponse updateAppointment(Long id, AppointmentUpdateRequest request) {
        requirePositiveAppointmentId(id);
        if (request == null) {
            throw new BadRequestException("Appointment update request is required");
        }
        validateAppointmentTextLengths(request.getDoctorName(), request.getHospitalName(), request.getAddress(), request.getNotes());

        Appointment appointment = appointmentRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment", "id", id.toString()));
        assertAppointmentAccess(appointment);

        if (isTerminal(appointment.getStatus())) {
            validateTerminalAppointmentUpdate(appointment, request);
            return appointmentMapper.toResponse(appointment);
        }

        validateAppointmentDateChange(appointment.getAppointmentDate(), request.getAppointmentDate());
        Optional<BookingRequest> linkedBooking = bookingRequestRepository.findByAppointment(appointment);
        if (isAppointmentDateChanged(appointment, request) && linkedBooking.isPresent()) {
            validateLinkedBookingDateChange(linkedBooking.get(), request.getAppointmentDate());
        }

        if (request.getDoctorName() != null) appointment.setDoctorName(normalizeOptionalText(request.getDoctorName()));
        if (request.getHospitalName() != null) appointment.setHospitalName(normalizeOptionalText(request.getHospitalName()));
        if (request.getAddress() != null) appointment.setAddress(normalizeOptionalText(request.getAddress()));
        if (request.getAppointmentDate() != null) {
            if (!Objects.equals(request.getAppointmentDate(), appointment.getAppointmentDate())) {
                appointment.setAppointmentDate(request.getAppointmentDate());
                appointment.setReminderSent(false);
            }
        }
        if (request.getNotes() != null) appointment.setNotes(normalizeOptionalText(request.getNotes()));

        Appointment saved = appointmentRepository.save(appointment);

        linkedBooking.ifPresent(booking -> {
            if (booking.getStatus() != BookingStatus.COMPLETED
                    && booking.getStatus() != BookingStatus.REJECTED
                    && booking.getStatus() != BookingStatus.CANCELLED) {
                if (request.getAppointmentDate() != null) {
                    booking.setScheduledAt(request.getAppointmentDate());
                }
                if (request.getAddress() != null) {
                    booking.setConfirmedLocation(appointment.getAddress());
                }
                if (request.getNotes() != null) {
                    booking.setConfirmedNote(appointment.getNotes());
                }
                bookingRequestRepository.save(booking);
            }
        });

        return appointmentMapper.toResponse(saved);
    }

    private boolean isAppointmentDateChanged(Appointment appointment, AppointmentUpdateRequest request) {
        return request.getAppointmentDate() != null
                && !Objects.equals(request.getAppointmentDate(), appointment.getAppointmentDate());
    }

    private void validateLinkedBookingDateChange(BookingRequest booking, Instant requestedDate) {
        if (booking.getDoctor() == null || booking.getDoctor().getId() == null || booking.getId() == null) {
            return;
        }
        if (booking.getStatus() != BookingStatus.APPROVED
                && booking.getStatus() != BookingStatus.ACTIVE
                && booking.getStatus() != BookingStatus.RESTRICTED) {
            return;
        }

        boolean hasConflict = bookingRequestRepository.existsByDoctorIdAndScheduledAtAndStatusInAndIdNot(
                booking.getDoctor().getId(),
                requestedDate,
                List.of(BookingStatus.APPROVED, BookingStatus.ACTIVE, BookingStatus.RESTRICTED),
                booking.getId()
        );
        if (hasConflict) {
            throw new BadRequestException("Bác sĩ đã có lịch hẹn khác vào thời gian này.");
        }
    }

    @Override
    @Transactional
    public AppointmentResponse cancelAppointment(Long id) {
        requirePositiveAppointmentId(id);

        Appointment appointment = appointmentRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment", "id", id.toString()));
        assertAppointmentAccess(appointment);

        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            return appointmentMapper.toResponse(appointment);
        }
        if (appointment.getStatus() == AppointmentStatus.COMPLETED) {
            throw new BadRequestException("Không thể hủy lịch khám đã hoàn tất");
        }

        appointment.setStatus(AppointmentStatus.CANCELLED);
        Appointment saved = appointmentRepository.save(appointment);

        bookingRequestRepository.findByAppointment(saved).ifPresent(booking -> {
            if (booking.getStatus() != BookingStatus.COMPLETED
                    && booking.getStatus() != BookingStatus.REJECTED
                    && booking.getStatus() != BookingStatus.CANCELLED) {
                booking.setStatus(BookingStatus.CANCELLED);
                booking.setCancellationReason("Hủy thông qua lịch hẹn");
                bookingRequestRepository.save(booking);
            }
        });

        return appointmentMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public AppointmentResponse completeAppointment(Long id) {
        requirePositiveAppointmentId(id);

        Appointment appointment = appointmentRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment", "id", id.toString()));
        assertAppointmentAccess(appointment);

        if (appointment.getStatus() == AppointmentStatus.COMPLETED) {
            return appointmentMapper.toResponse(appointment);
        }
        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new BadRequestException("Không thể hoàn tất lịch khám đã hủy");
        }
        assertVisitDayReached(appointment);

        appointment.setStatus(AppointmentStatus.COMPLETED);
        Appointment saved = appointmentRepository.save(appointment);

        bookingRequestRepository.findByAppointment(saved).ifPresent(booking -> {
            if (booking.getStatus() != BookingStatus.REJECTED
                    && booking.getStatus() != BookingStatus.CANCELLED) {
                booking.setStatus(BookingStatus.COMPLETED);
                bookingRequestRepository.save(booking);
            }
        });

        return appointmentMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public AppointmentResponse assignMember(Long id, AppointmentMemberRequest request) {
        requirePositiveAppointmentId(id);
        if (request == null) {
            throw new BadRequestException("Appointment member request is required");
        }
        requirePositiveHealthProfileId(request.getHealthProfileId());

        Appointment appointment = appointmentRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment", "id", id.toString()));
        assertAppointmentAccess(appointment);
        if (isTerminal(appointment.getStatus())) {
            throw new BadRequestException("Không thể đổi hồ sơ cho lịch khám đã kết thúc");
        }
        familySecurityUtil.checkCanWriteHealthProfile(request.getHealthProfileId());

        HealthProfile healthProfile = healthProfileRepository.findByIdAndDeletedAtIsNull(request.getHealthProfileId())
                .orElseThrow(() -> new ResourceNotFoundException("HealthProfile", "id", request.getHealthProfileId().toString()));

        Long sourceFamilyId = appointment.getHealthProfile().getFamily() != null ? appointment.getHealthProfile().getFamily().getId() : null;
        Long targetFamilyId = healthProfile.getFamily() != null ? healthProfile.getFamily().getId() : null;
        Long sourceUserId = appointment.getHealthProfile().getUser() != null ? appointment.getHealthProfile().getUser().getId() : null;
        Long targetUserId = healthProfile.getUser() != null ? healthProfile.getUser().getId() : null;
        boolean differentFamily = !Objects.equals(sourceFamilyId, targetFamilyId);
        boolean differentPersonalOwner = sourceFamilyId == null
                && (sourceUserId == null || !Objects.equals(sourceUserId, targetUserId));
        if (differentFamily || differentPersonalOwner) {
            throw new BadRequestException("Không thể chuyển lịch khám sang gia đình hoặc tài khoản khác");
        }

        appointment.setHealthProfile(healthProfile);
        Appointment saved = appointmentRepository.save(appointment);
        return appointmentMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public String getNotes(Long id) {
        requirePositiveAppointmentId(id);

        Appointment appointment = appointmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment", "id", id.toString()));
        Optional<BookingRequest> bookingOpt = bookingRequestRepository.findByAppointment(appointment);
        assertCanReadNotes(appointment, bookingOpt);
        return appointment.getResultNotes();
    }

    @Override
    @Transactional
    public AppointmentResponse updateNotes(Long id, AppointmentNotesRequest request) {
        requirePositiveAppointmentId(id);
        if (request == null) {
            throw new BadRequestException("Appointment notes request is required");
        }
        String resultNotes = normalizeRequiredText(request.getResultNotes(), "Ghi chú kết quả không được để trống", MAX_RESULT_NOTE_LENGTH);

        Appointment appointment = appointmentRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment", "id", id.toString()));
        Optional<BookingRequest> bookingOpt = bookingRequestRepository.findByAppointment(appointment);
        assertCanWriteNotes(appointment, bookingOpt);
        if (appointment.getStatus() == AppointmentStatus.SCHEDULED) {
            assertVisitDayReached(appointment);
        }

        appointment.setResultNotes(resultNotes);
        if (appointment.getStatus() != AppointmentStatus.SCHEDULED) {
            Appointment saved = appointmentRepository.save(appointment);
            return appointmentMapper.toResponse(saved);
        }

        appointment.setStatus(AppointmentStatus.COMPLETED);
        Appointment saved = appointmentRepository.save(appointment);

        bookingOpt.ifPresent(booking -> {
            if (booking.getStatus() == BookingStatus.APPROVED
                    || booking.getStatus() == BookingStatus.ACTIVE
                    || booking.getStatus() == BookingStatus.RESTRICTED) {
                booking.setStatus(BookingStatus.COMPLETED);
            }
            if (booking.getStatus() != BookingStatus.REJECTED && booking.getStatus() != BookingStatus.CANCELLED) {
                booking.setConfirmedNote(resultNotes);
                bookingRequestRepository.save(booking);
            }
        });

        return appointmentMapper.toResponse(saved);
    }

    private void assertCanReadNotes(Appointment appointment, Optional<BookingRequest> bookingOpt) {
        if (bookingOpt.isPresent()) {
            BookingRequest booking = bookingOpt.get();
            User currentUser = familySecurityUtil.getCurrentUser();
            if (currentUser != null && currentUser.getRole() == Role.ADMIN) {
                return;
            }
            if (currentUser != null
                    && currentUser.getRole() == Role.DOCTOR
                    && booking.getDoctor() != null
                    && Objects.equals(booking.getDoctor().getId(), currentUser.getId())) {
                if (!doctorCredentialPolicy.isEligibleDoctor(currentUser)) {
                    throw new AccessDeniedException("Quyền truy cập hồ sơ khám của bác sĩ đã hết hạn");
                }
                return;
            }
            familySecurityUtil.checkCanReadHealthProfile(appointment.getHealthProfile().getId());
        } else {
            assertAppointmentAccess(appointment);
        }
    }

    private void assertCanWriteNotes(Appointment appointment, Optional<BookingRequest> bookingOpt) {
        if (bookingOpt.isPresent()) {
            BookingRequest booking = bookingOpt.get();
            User currentUser = familySecurityUtil.getCurrentUser();
            boolean isAdmin = currentUser != null && currentUser.getRole() == Role.ADMIN;
            boolean isAssignedDoctor = currentUser != null
                    && currentUser.getRole() == Role.DOCTOR
                    && booking.getDoctor() != null
                    && Objects.equals(booking.getDoctor().getId(), currentUser.getId());

            if (isAssignedDoctor && !doctorCredentialPolicy.isEligibleDoctor(currentUser)) {
                throw new AccessDeniedException("Quyền cập nhật hồ sơ khám của bác sĩ đã hết hạn");
            }

            if (!isAdmin && !isAssignedDoctor) {
                throw new AccessDeniedException(
                        "Chỉ bác sĩ được phân công hoặc quản trị viên mới có quyền cập nhật ghi chú kết quả khám");
            }
        } else {
            assertAppointmentAccess(appointment);
        }
    }

    private void assertAppointmentAccess(Appointment appointment) {
        familySecurityUtil.checkCanWriteHealthProfile(appointment.getHealthProfile().getId());
    }

    private void validateCreateAppointmentDate(Instant appointmentDate) {
        if (appointmentDate == null || appointmentDate.isBefore(Instant.now())) {
            throw new BadRequestException("Ngày khám không được nằm trong quá khứ và không được để trống");
        }
    }

    private void requirePositiveHealthProfileId(Long healthProfileId) {
        if (healthProfileId == null || healthProfileId <= 0) {
            throw new BadRequestException("Health profile id must be positive");
        }
    }

    private void validateAppointmentTextLengths(
            String doctorName,
            String hospitalName,
            String address,
            String notes) {
        validateMaxLength(doctorName, MAX_DOCTOR_NAME_LENGTH, "Doctor name must be at most 200 characters");
        validateMaxLength(hospitalName, MAX_HOSPITAL_NAME_LENGTH, "Hospital name must be at most 200 characters");
        validateMaxLength(address, MAX_ADDRESS_LENGTH, "Address must be at most 500 characters");
        validateMaxLength(notes, MAX_APPOINTMENT_NOTE_LENGTH, "Appointment note must be at most 2000 characters");
    }

    private void validateMaxLength(String value, int maxLength, String message) {
        if (value != null && value.length() > maxLength) {
            throw new BadRequestException(message);
        }
    }

    private String normalizeRequiredText(String value, String message, int maxLength) {
        String normalized = normalizeOptionalText(value);
        if (normalized == null) {
            throw new BadRequestException(message);
        }
        validateMaxLength(normalized, maxLength, "Result note must be at most 4000 characters");
        return normalized;
    }

    private String normalizeOptionalText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private void validateAppointmentDateChange(Instant currentDate, Instant requestedDate) {
        if (requestedDate != null
                && !requestedDate.equals(currentDate)
                && requestedDate.isBefore(Instant.now())) {
            throw new BadRequestException("Ngày khám không được nằm trong quá khứ");
        }
    }

    private boolean isTerminal(AppointmentStatus status) {
        return status == AppointmentStatus.COMPLETED || status == AppointmentStatus.CANCELLED;
    }

    private void requirePositiveAppointmentId(Long id) {
        if (id == null || id <= 0) {
            throw new BadRequestException("Appointment id must be positive");
        }
    }

    private void validateTerminalAppointmentUpdate(Appointment appointment, AppointmentUpdateRequest request) {
        if (request.getDoctorName() != null && !Objects.equals(request.getDoctorName(), appointment.getDoctorName())
                || request.getHospitalName() != null && !Objects.equals(request.getHospitalName(), appointment.getHospitalName())
                || request.getAddress() != null && !Objects.equals(request.getAddress(), appointment.getAddress())
                || request.getAppointmentDate() != null && !Objects.equals(request.getAppointmentDate(), appointment.getAppointmentDate())
                || request.getNotes() != null && !Objects.equals(request.getNotes(), appointment.getNotes())) {
            throw new BadRequestException("Không thể thay đổi thông tin lịch khám đã hoàn tất hoặc đã hủy");
        }
    }

    /** A visit can only be closed with a result from its own day onwards. */
    private void assertVisitDayReached(Appointment appointment) {
        java.time.ZoneId zone = java.time.ZoneId.of("Asia/Ho_Chi_Minh");
        Instant visit = appointment.getAppointmentDate();
        if (visit != null && visit.atZone(zone).toLocalDate().isAfter(java.time.LocalDate.now(zone))) {
            throw new BadRequestException("Chưa tới ngày khám nên chưa thể ghi kết quả hoặc hoàn tất lịch này");
        }
    }
}
