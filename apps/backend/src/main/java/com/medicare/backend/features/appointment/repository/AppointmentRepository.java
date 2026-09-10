package com.medicare.backend.features.appointment.repository;

import jakarta.persistence.LockModeType;
import com.medicare.backend.features.appointment.entity.Appointment;
import com.medicare.backend.features.appointment.enums.AppointmentStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface AppointmentRepository extends JpaRepository<Appointment, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT appointment FROM Appointment appointment JOIN FETCH appointment.healthProfile WHERE appointment.id = :id")
    Optional<Appointment> findByIdForUpdate(@Param("id") Long id);
    @EntityGraph(attributePaths = {"healthProfile"})
    List<Appointment> findByHealthProfileIdOrderByAppointmentDateDescIdDesc(Long healthProfileId);

    @EntityGraph(attributePaths = {"healthProfile"})
    @Query(value = """
            SELECT appointment
            FROM Appointment appointment
            WHERE appointment.healthProfile.id = :healthProfileId
            ORDER BY appointment.appointmentDate DESC, appointment.id DESC
            """,
            countQuery = """
            SELECT COUNT(appointment)
            FROM Appointment appointment
            WHERE appointment.healthProfile.id = :healthProfileId
            """)
    Page<Appointment> findPageByHealthProfileId(@Param("healthProfileId") Long healthProfileId, Pageable pageable);

    List<Appointment> findAllByHealthProfileId(Long healthProfileId);

    @EntityGraph(attributePaths = {"healthProfile"})
    List<Appointment> findByHealthProfileIdAndStatusAndAppointmentDateAfterOrderByAppointmentDateAscIdAsc(
            Long healthProfileId, AppointmentStatus status, Instant date);

    @EntityGraph(attributePaths = {"healthProfile"})
    @Query(value = """
            SELECT appointment
            FROM Appointment appointment
            WHERE appointment.healthProfile.id = :healthProfileId
              AND appointment.status = :status
              AND appointment.appointmentDate > :date
            ORDER BY appointment.appointmentDate ASC, appointment.id ASC
            """,
            countQuery = """
            SELECT COUNT(appointment)
            FROM Appointment appointment
            WHERE appointment.healthProfile.id = :healthProfileId
              AND appointment.status = :status
              AND appointment.appointmentDate > :date
            """)
    Page<Appointment> findUpcomingPageByHealthProfileIdAndStatusAndAppointmentDateAfter(
            @Param("healthProfileId") Long healthProfileId,
            @Param("status") AppointmentStatus status,
            @Param("date") Instant date,
            Pageable pageable);

    @Query("""
            SELECT appointment
            FROM Appointment appointment
            JOIN appointment.healthProfile profile
            WHERE appointment.reminderSent = false
              AND appointment.status = :status
              AND appointment.appointmentDate BETWEEN :start AND :end
              AND profile.deletedAt IS NULL
            """)
    List<Appointment> findUpcomingUnremindedActiveProfileAppointments(
            @Param("status") AppointmentStatus status,
            @Param("start") Instant start,
            @Param("end") Instant end);

    @Query("SELECT a FROM Appointment a " +
           "JOIN FETCH a.healthProfile hp " +
           "WHERE (hp.family.id = :familyId OR (hp.family IS NULL AND EXISTS (SELECT 1 FROM ProfilePrivacyGrant g WHERE g.profile = hp AND g.family.id = :familyId AND g.revokedAt IS NULL))) " +
           "AND hp.deletedAt IS NULL " +
           "AND a.status = :status " +
           "AND a.appointmentDate >= :startOfDay " +
           "AND a.appointmentDate < :endOfDay " +
           "ORDER BY a.appointmentDate ASC, a.id ASC")
    List<Appointment> findScheduledAppointmentsForFamilyToday(
            @Param("familyId") Long familyId,
            @Param("status") AppointmentStatus status,
            @Param("startOfDay") Instant startOfDay,
            @Param("endOfDay") Instant endOfDay);

    @Query("SELECT a FROM Appointment a " +
           "JOIN FETCH a.healthProfile hp " +
           "WHERE hp.id = :profileId " +
           "AND hp.deletedAt IS NULL " +
           "AND a.status = :status " +
           "AND a.appointmentDate >= :startOfDay " +
           "AND a.appointmentDate < :endOfDay " +
           "ORDER BY a.appointmentDate ASC, a.id ASC")
    List<Appointment> findScheduledAppointmentsForProfileToday(
            @Param("profileId") Long profileId,
            @Param("status") AppointmentStatus status,
            @Param("startOfDay") Instant startOfDay,
            @Param("endOfDay") Instant endOfDay);
}
