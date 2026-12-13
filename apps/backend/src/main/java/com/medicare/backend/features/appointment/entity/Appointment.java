package com.medicare.backend.features.appointment.entity;

import com.medicare.backend.core.entity.BaseEntity;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "appointments", indexes = {
        @Index(name = "idx_appointments_profile", columnList = "health_profile_id"),
        @Index(name = "idx_appointments_date", columnList = "appointment_date")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Appointment extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "health_profile_id", nullable = false)
    private HealthProfile healthProfile;

    @org.hibernate.annotations.Formula("(select br.id from booking_requests br where br.appointment_id = id)")
    private Long bookingId;

    @Column(name = "doctor_name", length = 200)
    private String doctorName;

    @Column(name = "hospital_name", length = 200)
    private String hospitalName;

    @Column(columnDefinition = "TEXT")
    private String address;

    @Column(name = "appointment_date", nullable = false)
    private Instant appointmentDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private AppointmentStatus status = AppointmentStatus.SCHEDULED;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "result_notes", columnDefinition = "TEXT")
    private String resultNotes;

    @Column(name = "reminder_sent", nullable = false)
    @Builder.Default
    private Boolean reminderSent = false;

    @Version
    @Column(nullable = false)
    @Builder.Default
    private Long version = 0L;
}
