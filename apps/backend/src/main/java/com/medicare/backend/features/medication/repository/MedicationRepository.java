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
}
