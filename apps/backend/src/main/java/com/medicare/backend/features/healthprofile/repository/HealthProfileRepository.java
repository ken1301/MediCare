package com.medicare.backend.features.healthprofile.repository;

import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Collection;
import java.util.Optional;

@Repository
public interface HealthProfileRepository extends JpaRepository<HealthProfile, Long> {
    List<HealthProfile> findByFamilyIdAndDeletedAtIsNull(Long familyId);
    @Query("""
            SELECT DISTINCT hp
            FROM HealthProfile hp
            LEFT JOIN FETCH hp.user
            LEFT JOIN FETCH hp.family
            LEFT JOIN ProfilePrivacyGrant grant
                ON grant.profile = hp
                AND grant.family.id = :familyId
                AND grant.revokedAt IS NULL
            WHERE hp.deletedAt IS NULL
              AND (hp.family.id = :familyId OR (hp.family IS NULL AND grant.id IS NOT NULL))
            ORDER BY hp.createdAt ASC, hp.id ASC
            """)
    List<HealthProfile> findReadableByFamilyIdAndDeletedAtIsNull(@Param("familyId") Long familyId);
    @EntityGraph(attributePaths = {"user", "family"})
    @Query(value = """
            SELECT hp
            FROM HealthProfile hp
            WHERE hp.deletedAt IS NULL
              AND (
                    hp.family.id = :familyId
                    OR (
                        hp.family IS NULL
                        AND EXISTS (
                            SELECT grant.id
                            FROM ProfilePrivacyGrant grant
                            WHERE grant.profile = hp
                              AND grant.family.id = :familyId
                              AND grant.revokedAt IS NULL
                        )
                        AND NOT EXISTS (
                            SELECT familyProfile.id
                            FROM HealthProfile familyProfile
                            WHERE familyProfile.user.id = hp.user.id
                              AND familyProfile.family.id = :familyId
                              AND familyProfile.isChild = false
                              AND familyProfile.deletedAt IS NULL
                        )
                    )
                  )
            ORDER BY hp.createdAt ASC, hp.id ASC
            """,
            countQuery = """
            SELECT COUNT(hp)
            FROM HealthProfile hp
            WHERE hp.deletedAt IS NULL
              AND (
                    hp.family.id = :familyId
                    OR (
                        hp.family IS NULL
                        AND EXISTS (
                            SELECT grant.id
                            FROM ProfilePrivacyGrant grant
                            WHERE grant.profile = hp
                              AND grant.family.id = :familyId
                              AND grant.revokedAt IS NULL
                        )
                        AND NOT EXISTS (
                            SELECT familyProfile.id
                            FROM HealthProfile familyProfile
                            WHERE familyProfile.user.id = hp.user.id
                              AND familyProfile.family.id = :familyId
                              AND familyProfile.isChild = false
                              AND familyProfile.deletedAt IS NULL
                        )
                    )
                  )
            """)
    Page<HealthProfile> findReadablePageByFamilyIdAndDeletedAtIsNull(
            @Param("familyId") Long familyId, Pageable pageable);
    @EntityGraph(attributePaths = {"family"})
    List<HealthProfile> findByUserIdAndDeletedAtIsNull(Long userId);
    @EntityGraph(attributePaths = {"family"})
    List<HealthProfile> findAllByUserId(Long userId);
    List<HealthProfile> findByFamilyId(Long familyId);
    Optional<HealthProfile> findByIdAndDeletedAtIsNull(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select hp from HealthProfile hp where hp.id = :id and hp.deletedAt is null")
    Optional<HealthProfile> findByIdForUpdateAndDeletedAtIsNull(@Param("id") Long id);

    Optional<HealthProfile> findFirstByFamilyIdAndUserIdAndIsChildFalseAndDeletedAtIsNull(Long familyId, Long userId);
    boolean existsByUserIdAndFamilyIdAndDeletedAtIsNull(Long userId, Long familyId);
    boolean existsByUserIdAndFamilyIsNullAndDeletedAtIsNull(Long userId);
    Optional<HealthProfile> findFirstByUserIdAndFamilyIsNullAndIsChildFalseAndDeletedAtIsNull(Long userId);
    @Query("""
            SELECT hp
            FROM HealthProfile hp
            WHERE hp.family.id = :familyId
              AND hp.isChild = true
              AND hp.deletedAt IS NULL
            ORDER BY hp.createdAt ASC, hp.id ASC
            """)
    List<HealthProfile> findByFamilyIdAndIsChildTrueAndDeletedAtIsNull(@Param("familyId") Long familyId);
    @Query("""
            SELECT DISTINCT hp
            FROM HealthProfile hp
            LEFT JOIN FETCH hp.user
            LEFT JOIN FETCH hp.family
            LEFT JOIN ProfilePrivacyGrant grant
                ON grant.profile = hp
                AND grant.family.id = :familyId
                AND grant.revokedAt IS NULL
            WHERE hp.deletedAt IS NULL
              AND hp.isChild = false
              AND hp.user.id IN :userIds
              AND (hp.family.id = :familyId OR (hp.family IS NULL AND grant.id IS NOT NULL))
            """)
    List<HealthProfile> findReadableMemberProfiles(
            @Param("familyId") Long familyId,
            @Param("userIds") Collection<Long> userIds);
    boolean existsByIdAndFamilyIdAndIsChildTrueAndDeletedAtIsNull(Long id, Long familyId);
}
