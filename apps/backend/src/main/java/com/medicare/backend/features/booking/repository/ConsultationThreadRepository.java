package com.medicare.backend.features.booking.repository;

import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.enums.BookingStatus;
import com.medicare.backend.features.booking.entity.ConsultationThread;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.stereotype.Repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

@Repository
public interface ConsultationThreadRepository extends JpaRepository<ConsultationThread, Long> {
    Optional<ConsultationThread> findByPatientIdAndDoctorIdAndHealthProfileId(
            Long patientId, Long doctorId, Long healthProfileId);

    @EntityGraph(attributePaths = {
            "patient", "doctor", "healthProfile", "healthProfile.user", "healthProfile.family"
    })
    @Query("SELECT thread FROM ConsultationThread thread WHERE thread.id = :threadId")
    Optional<ConsultationThread> findAccessContextById(@Param("threadId") Long threadId);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"patient", "doctor"})
    java.util.List<ConsultationThread> findAllByPatientIdOrDoctorId(Long patientId, Long doctorId);

    @EntityGraph(attributePaths = {"patient", "doctor"})
    @Query(value = """
            SELECT thread
            FROM ConsultationThread thread
            WHERE (thread.patient.id = :userId OR thread.doctor.id = :userId)
              AND EXISTS (
                  SELECT booking.id
                  FROM BookingRequest booking
                  WHERE booking.thread.id = thread.id
                    AND booking.requestType = :requestType
                    AND booking.status IN :statuses
              )
            ORDER BY thread.id DESC
            """,
            countQuery = """
            SELECT COUNT(thread)
            FROM ConsultationThread thread
            WHERE (thread.patient.id = :userId OR thread.doctor.id = :userId)
              AND EXISTS (
                  SELECT booking.id
                  FROM BookingRequest booking
                  WHERE booking.thread.id = thread.id
                    AND booking.requestType = :requestType
                    AND booking.status IN :statuses
              )
            """)
    Page<ConsultationThread> findPageByParticipantIdAndBookingStatusIn(
            @Param("userId") Long userId,
            @Param("requestType") BookingRequestType requestType,
            @Param("statuses") java.util.Collection<BookingStatus> statuses,
            Pageable pageable);

    @Query("SELECT CASE WHEN COUNT(t) > 0 THEN true ELSE false END FROM ConsultationThread t WHERE t.id = :threadId AND (t.patient.id = :userId OR t.doctor.id = :userId)")
    boolean existsByIdAndParticipantId(@Param("threadId") Long threadId, @Param("userId") Long userId);
}
