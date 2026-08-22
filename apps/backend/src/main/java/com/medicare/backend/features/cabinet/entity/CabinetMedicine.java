package com.medicare.backend.features.cabinet.entity;

import com.medicare.backend.core.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.ZoneId;

@Entity
@Table(name = "cabinet_medicines", indexes = {
        @Index(name = "idx_cabinet_medicines_cabinet", columnList = "cabinet_id"),
        @Index(name = "idx_cabinet_medicines_expiry", columnList = "expiry_date")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CabinetMedicine extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cabinet_id", nullable = false)
    private MedicineCabinet cabinet;

    @Column(name = "medicine_name", nullable = false, length = 200)
    private String medicineName;

    @Column(nullable = false, precision = 12, scale = 3)
    @Builder.Default
    private java.math.BigDecimal quantity = java.math.BigDecimal.ZERO;

    @Column(length = 50)
    private String unit;

    @Enumerated(EnumType.STRING)
    @Column(name = "inventory_unit", length = 30)
    private com.medicare.backend.features.medication.enums.MedicineUnit inventoryUnit;

    @Column(name = "expiry_date")
    private LocalDate expiryDate;

    @Column(name = "added_date", nullable = false)
    @Builder.Default
    private LocalDate addedDate = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Version
    @Column(nullable = false)
    @Builder.Default
    private Long version = 0L;
}
