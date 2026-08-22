package com.medicare.backend.features.medication.entity;

import com.medicare.backend.core.entity.BaseEntity;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;

@Entity
@Table(name = "medications", indexes = {
        @Index(name = "idx_medications_profile", columnList = "health_profile_id")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Medication extends BaseEntity {

    @Version
    @Column(nullable = false)
    @Builder.Default
    private Long version = 0L;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "health_profile_id", nullable = false)
    private HealthProfile healthProfile;

    @Column(name = "medicine_name", nullable = false, length = 200)
    private String medicineName;

    @Column(length = 100)
    private String dosage;

    @Column(name = "dose_quantity", precision = 12, scale = 3)
    private java.math.BigDecimal doseQuantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "dose_unit", length = 30)
    private com.medicare.backend.features.medication.enums.MedicineUnit doseUnit;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private MedicationFrequency frequency;

    @Column(name = "times_per_day")
    @Builder.Default
    private Integer timesPerDay = 1;

    @Column(name = "time_slots", columnDefinition = "TEXT")
    private String timeSlots;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private MedicationStatus status = MedicationStatus.ACTIVE;

    @Column(columnDefinition = "TEXT")
    private String notes;
}
