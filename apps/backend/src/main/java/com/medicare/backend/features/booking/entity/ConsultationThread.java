package com.medicare.backend.features.booking.entity;

import com.medicare.backend.core.entity.BaseEntity;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "consultation_threads", indexes = {
        @Index(name = "idx_consultation_thread_profile_pair", columnList = "patient_id, doctor_id, health_profile_id", unique = true)
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConsultationThread extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private User patient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "doctor_id", nullable = false)
    private User doctor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "health_profile_id", nullable = false)
    private HealthProfile healthProfile;
}
