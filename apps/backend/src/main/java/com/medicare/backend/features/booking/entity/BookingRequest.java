package com.medicare.backend.features.booking.entity;

import com.medicare.backend.core.entity.BaseEntity;
import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "booking_requests", indexes = {
        @Index(name = "idx_booking_requests_patient", columnList = "patient_id"),
        @Index(name = "idx_booking_requests_doctor", columnList = "doctor_id"),
        @Index(name = "idx_booking_requests_profile", columnList = "health_profile_id"),
        @Index(name = "idx_booking_requests_status", columnList = "status"),
        @Index(name = "idx_booking_requests_scheduled_at", columnList = "scheduled_at")
})

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingRequest extends BaseEntity {

    @Column(name = "client_request_id", length = 80, updatable = false)
    private String clientRequestId;

    @Column(name = "requested_family_id", updatable = false)
    private Long requestedFamilyId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private User patient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "doctor_id", nullable = false)
    private User doctor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "health_profile_id")
    private HealthProfile healthProfile;

    @Column(name = "family_name", length = 100)
    private String familyName;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false, length = 30)
    private BookingRequestType requestType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private BookingStatus status = BookingStatus.PENDING;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String note;

    @Column(name = "preferred_time_note", length = 500)
    private String preferredTimeNote;

    @Column(name = "preferred_at")
    private Instant preferredAt;

    @Column(name = "reject_reason", length = 1000)
    private String rejectReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "consultation_thread_id")
    private ConsultationThread thread;

    @Column(name = "scheduled_at")
    private Instant scheduledAt;

    @Column(name = "reschedule_requested_at")
    private Instant rescheduleRequestedAt;

    @Column(name = "reschedule_decline_reason", length = 2000)
    private String rescheduleDeclineReason;

    @Column(name = "queue_number")
    private Integer queueNumber;

    @Column(name = "queue_date")
    private LocalDate queueDate;

    @Column(name = "queue_shift", length = 10)
    private String queueShift;

    @Column(name = "confirmed_location", length = 300)
    private String confirmedLocation;

    @Column(name = "confirmed_note", columnDefinition = "TEXT")
    private String confirmedNote;

    @Column(name = "cancellation_reason", columnDefinition = "TEXT")
    private String cancellationReason;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "appointment_id")
    private Appointment appointment;

    @Version
    @Column(nullable = false)
    @Builder.Default
    private Long version = 0L;

    /** Clear a pending change proposal through every booking cancellation/completion path. */
    public void setStatus(BookingStatus status) {
        this.status = status;
        if (status == BookingStatus.CANCELLED || status == BookingStatus.COMPLETED) {
            this.rescheduleRequestedAt = null;
        }
    }
}
