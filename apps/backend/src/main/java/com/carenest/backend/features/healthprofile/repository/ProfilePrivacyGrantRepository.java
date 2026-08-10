package com.carenest.backend.features.healthprofile.repository;

import com.carenest.backend.features.healthprofile.entity.ProfilePrivacyGrant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProfilePrivacyGrantRepository extends JpaRepository<ProfilePrivacyGrant, Long> {
    Optional<ProfilePrivacyGrant> findByProfileIdAndFamilyId(Long profileId, Long familyId);
    Optional<ProfilePrivacyGrant> findByProfileIdAndFamilyIdAndRevokedAtIsNull(Long profileId, Long familyId);
    boolean existsByProfileIdAndFamilyIdAndRevokedAtIsNull(Long profileId, Long familyId);
    List<ProfilePrivacyGrant> findByFamilyIdAndRevokedAtIsNull(Long familyId);
    List<ProfilePrivacyGrant> findByProfileIdAndRevokedAtIsNull(Long profileId);
}
