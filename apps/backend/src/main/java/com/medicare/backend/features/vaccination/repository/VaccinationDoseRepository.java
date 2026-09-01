package com.medicare.backend.features.vaccination.repository;

import com.medicare.backend.features.vaccination.entity.VaccinationDose;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface VaccinationDoseRepository extends JpaRepository<VaccinationDose, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM VaccinationDose v JOIN FETCH v.vaccinationRecord r JOIN FETCH r.healthProfile hp WHERE v.id = :doseId")
    Optional<VaccinationDose> findByIdForUpdate(@Param("doseId") Long doseId);

    List<VaccinationDose> findAllByVaccinationRecordIdOrderByDoseNumberAsc(Long vaccinationRecordId);

    @Query("SELECT v FROM VaccinationDose v " +
           "WHERE v.vaccinationRecord.id IN :recordIds " +
           "ORDER BY v.vaccinationRecord.id ASC, v.doseNumber ASC")
    List<VaccinationDose> findAllByVaccinationRecordIdInOrderByRecordIdAndDoseNumber(
            @Param("recordIds") List<Long> recordIds);
    Optional<VaccinationDose> findByVaccinationRecordIdAndDoseNumber(Long recordId, Integer doseNumber);

    @Query("SELECT v FROM VaccinationDose v " +
           "JOIN FETCH v.vaccinationRecord r " +
           "JOIN FETCH r.healthProfile hp " +
           "WHERE hp.family.id = :familyId " +
           "AND hp.deletedAt IS NULL " +
           "AND v.status = :status " +
           "ORDER BY v.scheduledDate ASC")
    List<VaccinationDose> findUpcomingDosesForFamily(
            @Param("familyId") Long familyId,
            @Param("status") com.medicare.backend.features.vaccination.enums.DoseStatus status);

    @Query("SELECT v FROM VaccinationDose v " +
           "JOIN FETCH v.vaccinationRecord r " +
           "JOIN FETCH r.healthProfile hp " +
           "WHERE (hp.family.id = :familyId OR (hp.family IS NULL AND EXISTS (SELECT 1 FROM ProfilePrivacyGrant g WHERE g.profile = hp AND g.family.id = :familyId AND g.revokedAt IS NULL))) " +
           "AND hp.deletedAt IS NULL " +
           "AND v.status = :status " +
           "AND v.scheduledDate BETWEEN :startDate AND :endDate " +
           "ORDER BY v.scheduledDate ASC")
    List<VaccinationDose> findUpcomingDosesForFamilyBetween(
            @Param("familyId") Long familyId,
            @Param("status") com.medicare.backend.features.vaccination.enums.DoseStatus status,
            @Param("startDate") java.time.LocalDate startDate,
            @Param("endDate") java.time.LocalDate endDate);

    @Query("SELECT v FROM VaccinationDose v " +
           "JOIN FETCH v.vaccinationRecord r " +
           "JOIN FETCH r.healthProfile hp " +
           "WHERE hp.id = :profileId " +
           "AND hp.deletedAt IS NULL " +
           "AND v.status = :status " +
           "AND v.scheduledDate BETWEEN :startDate AND :endDate " +
           "ORDER BY v.scheduledDate ASC")
    List<VaccinationDose> findUpcomingDosesForProfileBetween(
            @Param("profileId") Long profileId,
            @Param("status") com.medicare.backend.features.vaccination.enums.DoseStatus status,
            @Param("startDate") java.time.LocalDate startDate,
            @Param("endDate") java.time.LocalDate endDate);
}
