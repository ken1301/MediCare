package com.medicare.backend.features.healthprofile.entity;

import com.medicare.backend.core.entity.BaseEntity;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.healthprofile.enums.BloodType;
import com.medicare.backend.features.healthprofile.enums.DrugAllergyStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "health_profiles", indexes = {
        @Index(name = "idx_health_profiles_user", columnList = "user_id"),
        @Index(name = "idx_health_profiles_family", columnList = "family_id")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HealthProfile extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "family_id")
    private Family family;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Gender gender;

    @Column(length = 50)
    private String relationship;

    @Enumerated(EnumType.STRING)
    @Column(name = "blood_type", length = 15)
    private BloodType bloodType;

    @Column(columnDefinition = "TEXT")
    private String allergies;

    @Enumerated(EnumType.STRING)
    @Column(name = "drug_allergy_status", nullable = false, length = 20)
    @Builder.Default
    private DrugAllergyStatus drugAllergyStatus = DrugAllergyStatus.NOT_DECLARED;

    @Column(name = "chronic_diseases", columnDefinition = "TEXT")
    private String chronicDiseases;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "emergency_contact_name", length = 100)
    private String emergencyContactName;

    @Column(name = "emergency_contact_phone", length = 20)
    private String emergencyContactPhone;

    @Column(name = "avatar_url", length = 500)
    private String avatarUrl;

    @Column(name = "is_child", nullable = false)
    @Builder.Default
    private Boolean isChild = false;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Version
    @Column(name = "version", nullable = false)
    @Builder.Default
    private Long version = 0L;
}
