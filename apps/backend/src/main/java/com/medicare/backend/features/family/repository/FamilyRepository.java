package com.medicare.backend.features.family.repository;

import com.medicare.backend.features.family.entity.Family;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface FamilyRepository extends JpaRepository<Family, Long> {
    Optional<Family> findByJoinCode(String joinCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select family from Family family where family.joinCode = :joinCode")
    Optional<Family> findByJoinCodeForUpdate(@Param("joinCode") String joinCode);
    boolean existsByJoinCode(String joinCode);
    boolean existsByOwnerId(Long ownerId);

    @Query(value = "select cast(pg_advisory_xact_lock(:lockKey) as text)", nativeQuery = true)
    String acquireJoinCodeAllocationLock(@Param("lockKey") long lockKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select family from Family family where family.id = :familyId")
    Optional<Family> findByIdForUpdate(@Param("familyId") Long familyId);
}
