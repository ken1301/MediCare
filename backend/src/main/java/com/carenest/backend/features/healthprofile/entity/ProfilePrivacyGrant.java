package com.carenest.backend.features.healthprofile.entity;

import com.carenest.backend.core.entity.BaseEntity;
import com.carenest.backend.features.family.entity.Family;
import com.carenest.backend.features.healthprofile.enums.PrivacyAccessLevel;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "profile_privacy_grants",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_profile_privacy_grants", columnNames = {"profile_id", "family_id"})
        },
        indexes = {
                @Index(name = "idx_profile_privacy_grants_profile_id", columnList = "profile_id"),
                @Index(name = "idx_profile_privacy_grants_family_id", columnList = "family_id")
        })
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProfilePrivacyGrant extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "profile_id", nullable = false)
    private HealthProfile profile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "family_id", nullable = false)
    private Family family;

    @Enumerated(EnumType.STRING)
    @Column(name = "access_level", nullable = false, length = 16)
    private PrivacyAccessLevel accessLevel;

    @Column(name = "revoked_at")
    private Instant revokedAt;
}
