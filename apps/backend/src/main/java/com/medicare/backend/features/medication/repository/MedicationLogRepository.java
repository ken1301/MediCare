package com.medicare.backend.features.medication.repository;

import com.medicare.backend.features.medication.entity.MedicationLog;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface MedicationLogRepository extends JpaRepository<MedicationLog, Long> {

    Optional<MedicationLog> findByIdAndMedicationHealthProfileId(Long id, Long profileId);
    List<MedicationLog> findAllByMedicationId(Long medicationId);
    List<MedicationLog> findAllByMedicationIdAndScheduledTimeBetween(Long medicationId, Instant start, Instant end);
    @Query("""
            SELECT log
            FROM MedicationLog log
            JOIN FETCH log.medication medication
            JOIN FETCH medication.healthProfile profile
            WHERE profile.id = :profileId
              AND profile.deletedAt IS NULL
              AND medication.status = :medicationStatus
              AND log.scheduledTime >= :start
              AND log.scheduledTime < :end
            ORDER BY log.scheduledTime ASC
            """)
    List<MedicationLog> findAllActiveByProfileIdAndScheduledTimeBetween(
            @Param("profileId") Long profileId,
            @Param("medicationStatus") MedicationStatus medicationStatus,
            @Param("start") Instant start,
            @Param("end") Instant end);

    /** Like the query above, for callers that also need courses that have ended. */
    @Query("""
            SELECT log
            FROM MedicationLog log
            JOIN FETCH log.medication medication
            JOIN medication.healthProfile profile
            WHERE profile.id = :profileId
              AND profile.deletedAt IS NULL
              AND medication.status IN :medicationStatuses
              AND log.scheduledTime >= :start
              AND log.scheduledTime < :end
            ORDER BY log.scheduledTime ASC, medication.id ASC
            """)
    List<MedicationLog> findAllByProfileIdAndMedicationStatusInAndScheduledTimeBetween(
            @Param("profileId") Long profileId,
            @Param("medicationStatuses") java.util.Collection<MedicationStatus> medicationStatuses,
            @Param("start") Instant start,
            @Param("end") Instant end);

    boolean existsByMedicationIdAndScheduledTime(Long medicationId, Instant scheduledTime);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT log FROM MedicationLog log WHERE log.id = :id")
    Optional<MedicationLog> findByIdForUpdate(@Param("id") Long id);

    /**
     * Doses still waiting for a reminder at the same time and for the same profile as the given one.
     * One ordered query takes every lock, so two workers cannot deadlock on the same group.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT log
            FROM MedicationLog log
            WHERE log.status = :status
              AND log.isNotified = false
              AND log.scheduledTime = (
                  SELECT due.scheduledTime FROM MedicationLog due WHERE due.id = :logId)
              AND log.medication.id IN (
                  SELECT medication.id
                  FROM Medication medication
                  WHERE medication.healthProfile.deletedAt IS NULL
                    AND medication.healthProfile.id = (
                        SELECT due.medication.healthProfile.id FROM MedicationLog due WHERE due.id = :logId))
            ORDER BY log.id
            """)
    List<MedicationLog> findReminderGroupForUpdate(
            @Param("logId") Long logId,
            @Param("status") com.medicare.backend.features.medication.enums.MedicationLogStatus status);

    @Query("""
            SELECT log
            FROM MedicationLog log
            JOIN log.medication medication
            JOIN medication.healthProfile profile
            WHERE log.status = :status
              AND log.isNotified = false
              AND log.scheduledTime BETWEEN :start AND :end
              AND profile.deletedAt IS NULL
            """)
    List<MedicationLog> findUpcomingUnnotifiedActiveProfileLogs(
            @Param("status") com.medicare.backend.features.medication.enums.MedicationLogStatus status,
            @Param("start") Instant start,
            @Param("end") Instant end);

    @Query("SELECT m FROM MedicationLog m " +
           "JOIN FETCH m.medication med " +
           "JOIN FETCH med.healthProfile hp " +
           "WHERE (hp.family.id = :familyId OR (hp.family IS NULL AND EXISTS (SELECT 1 FROM ProfilePrivacyGrant g WHERE g.profile = hp AND g.family.id = :familyId AND g.revokedAt IS NULL))) " +
           "AND hp.deletedAt IS NULL " +
           "AND m.status = :status " +
           "AND m.scheduledTime >= :startOfDay " +
           "AND m.scheduledTime < :endOfDay " +
           "ORDER BY m.scheduledTime ASC")
    List<MedicationLog> findPendingTasksForFamilyToday(
            @Param("familyId") Long familyId,
            @Param("status") com.medicare.backend.features.medication.enums.MedicationLogStatus status,
            @Param("startOfDay") Instant startOfDay,
            @Param("endOfDay") Instant endOfDay);

    @Query("SELECT m FROM MedicationLog m " +
           "JOIN FETCH m.medication med " +
           "JOIN FETCH med.healthProfile hp " +
           "WHERE hp.id = :profileId " +
           "AND hp.deletedAt IS NULL " +
           "AND m.status = :status " +
           "AND m.scheduledTime >= :startOfDay " +
           "AND m.scheduledTime < :endOfDay " +
           "ORDER BY m.scheduledTime ASC")
    List<MedicationLog> findPendingTasksForProfileToday(
            @Param("profileId") Long profileId,
            @Param("status") com.medicare.backend.features.medication.enums.MedicationLogStatus status,
            @Param("startOfDay") Instant startOfDay,
            @Param("endOfDay") Instant endOfDay);
}
