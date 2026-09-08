package com.medicare.backend.features.healthprofile.repository;

import com.medicare.backend.features.healthprofile.entity.ProfilePrivacyGrant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ProfilePrivacyGrantRepository extends JpaRepository<ProfilePrivacyGrant, Long> {
    Optional<ProfilePrivacyGrant> findByProfileIdAndFamilyId(Long profileId, Long familyId);
    Optional<ProfilePrivacyGrant> findByProfileIdAndFamilyIdAndRevokedAtIsNull(Long profileId, Long familyId);
    boolean existsByProfileIdAndFamilyIdAndRevokedAtIsNull(Long profileId, Long familyId);
    boolean existsByProfileIdAndFamilyIdInAndRevokedAtIsNull(Long profileId, Collection<Long> familyIds);
    List<ProfilePrivacyGrant> findByFamilyIdAndRevokedAtIsNull(Long familyId);
    List<ProfilePrivacyGrant> findAllByFamilyIdAndProfileIdIn(Long familyId, Collection<Long> profileIds);
    List<ProfilePrivacyGrant> findAllByProfileIdAndFamilyIdIn(Long profileId, Collection<Long> familyIds);
    List<ProfilePrivacyGrant> findByProfileIdAndRevokedAtIsNull(Long profileId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update ProfilePrivacyGrant grant
               set grant.revokedAt = :revokedAt
             where grant.family.id = :familyId
               and grant.profile.id in (
                   select profile.id
                     from HealthProfile profile
                    where profile.user.id = :userId
                      and profile.family is null
               )
               and grant.revokedAt is null
            """)
    int revokePersonalProfileGrants(
            @Param("familyId") Long familyId,
            @Param("userId") Long userId,
            @Param("revokedAt") java.time.Instant revokedAt
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update ProfilePrivacyGrant grant
               set grant.revokedAt = :revokedAt
             where grant.profile.id = :profileId
               and grant.revokedAt is null
            """)
    int revokeActiveGrantsForProfile(
            @Param("profileId") Long profileId,
            @Param("revokedAt") java.time.Instant revokedAt
    );
}
