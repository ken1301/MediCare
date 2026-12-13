package com.medicare.backend.features.booking.dto.response;

import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.enums.BookingStatus;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class BookingResponse {
    private Long id;
    private Long patientId;
    private String patientFullName;
    private String contactFullName;
    private String patientAvatarUrl;
    private Long doctorId;
    private String doctorFullName;
    private String doctorAvatarUrl;
    private String doctorSpecialty;
    private String doctorHospitalName;
    private Long healthProfileId;
    private String healthProfileName;
    private String familyName;
    private BookingRequestType requestType;
    private BookingStatus status;
    private String note;
    private String preferredTimeNote;
    private Instant preferredAt;
    private String rejectReason;
    private Instant scheduledAt;
    private Instant rescheduleRequestedAt;
    private String rescheduleDeclineReason;
    private Integer queueNumber;
    private String confirmedLocation;
    private String confirmedNote;
    private String cancellationReason;
    private Long appointmentId;
    private String appointmentStatus;
    private Instant createdAt;
    private Instant updatedAt;
}
