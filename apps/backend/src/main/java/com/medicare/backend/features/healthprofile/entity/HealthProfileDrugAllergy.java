package com.medicare.backend.features.healthprofile.entity;

import com.medicare.backend.core.entity.BaseEntity;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "health_profile_drug_allergies", uniqueConstraints = @UniqueConstraint(
        name = "uk_health_profile_drug_allergies", columnNames = {"health_profile_id", "kind", "catalog_key"}))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HealthProfileDrugAllergy extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "health_profile_id", nullable = false)
    private HealthProfile healthProfile;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DrugAllergyKind kind;

    @Column(name = "catalog_key", nullable = false, length = 100)
    private String catalogKey;
}
