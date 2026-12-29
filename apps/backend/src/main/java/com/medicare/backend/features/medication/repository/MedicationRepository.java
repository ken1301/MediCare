package com.medicare.backend.features.medication.repository;

import com.medicare.backend.features.medication.entity.Medication;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MedicationRepository extends JpaRepository<Medication, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Medication m WHERE m.id = :medicationId")
    java.util.Optional<Medication> findByIdForUpdate(@Param("medicationId") Long medicationId);

    List<Medication> findAllByStatusAndEndDateIsNull(MedicationStatus status);
    List<Medication> findByHealthProfileId(Long healthProfileId);
    List<Medication> findAllByHealthProfileId(Long healthProfileId);
    @EntityGraph(attributePaths = {"healthProfile"})
    Page<Medication> findAllByHealthProfileId(Long healthProfileId, Pageable pageable);

    /** Medicines in use today: active and not past their last day. */
    @Query("""
            SELECT m FROM Medication m
            WHERE m.healthProfile.id = :profileId
              AND m.status = com.medicare.backend.features.medication.enums.MedicationStatus.ACTIVE
              AND (m.endDate IS NULL OR m.endDate >= :today)
            ORDER BY m.id
            """)
    List<Medication> findCurrentByHealthProfileId(
            @Param("profileId") Long profileId, @Param("today") java.time.LocalDate today);
}
