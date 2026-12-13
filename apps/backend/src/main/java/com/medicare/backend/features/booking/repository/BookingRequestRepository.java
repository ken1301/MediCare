package com.medicare.backend.features.booking.repository;

import com.medicare.backend.features.booking.entity.BookingRequest;
import com.medicare.backend.features.appointment.entity.Appointment;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.booking.enums.BookingStatus;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.time.Instant;
import java.time.LocalDate;

@Repository
public interface BookingRequestRepository extends JpaRepository<BookingRequest, Long> {

    Optional<BookingRequest> findByPatientIdAndClientRequestId(Long patientId, String clientRequestId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM BookingRequest b WHERE b.doctor.id = :doctorId AND b.status IN :statuses ORDER BY b.id ASC")
    List<BookingRequest> findAllByDoctorIdAndStatusInOrderByIdAsc(
        @Param("doctorId") Long doctorId,
        @Param("statuses") Collection<BookingStatus> statuses
    );
    @EntityGraph(attributePaths = {"patient", "doctor", "healthProfile", "appointment"})
    List<BookingRequest> findAllByDoctorIdOrderByCreatedAtDescIdDesc(Long doctorId);

    @EntityGraph(attributePaths = {"patient", "doctor", "healthProfile", "appointment"})
    @Query(
        value = "SELECT b FROM BookingRequest b WHERE b.doctor.id = :doctorId ORDER BY b.createdAt DESC, b.id DESC",
        countQuery = "SELECT COUNT(b) FROM BookingRequest b WHERE b.doctor.id = :doctorId"
    )
    Page<BookingRequest> findPageByDoctorIdOrderByCreatedAtDescIdDesc(
        @Param("doctorId") Long doctorId, Pageable pageable
    );

    @EntityGraph(attributePaths = {"patient", "doctor", "healthProfile", "appointment"})
    List<BookingRequest> findAllByPatientIdOrderByCreatedAtDescIdDesc(Long patientId);

    @EntityGraph(attributePaths = {"patient", "doctor", "healthProfile", "appointment"})
    @Query(
        value = "SELECT b FROM BookingRequest b WHERE b.patient.id = :patientId ORDER BY b.createdAt DESC, b.id DESC",
        countQuery = "SELECT COUNT(b) FROM BookingRequest b WHERE b.patient.id = :patientId"
    )
    Page<BookingRequest> findPageByPatientIdOrderByCreatedAtDescIdDesc(
        @Param("patientId") Long patientId, Pageable pageable
    );

    List<BookingRequest> findAllByHealthProfileId(Long healthProfileId);

    boolean existsByPatientIdAndDoctorIdAndRequestTypeAndNote(
        Long patientId, Long doctorId, BookingRequestType requestType, String note
    );

    java.util.Optional<BookingRequest> findFirstByPatientIdAndDoctorIdAndHealthProfileIdAndRequestTypeAndStatusInOrderByCreatedAtDescIdDesc(
        Long patientId, Long doctorId, Long healthProfileId, BookingRequestType requestType, List<BookingStatus> statuses
    );

    java.util.Optional<BookingRequest> findFirstByThreadIdAndRequestTypeAndStatusInOrderByCreatedAtDescIdDesc(
        Long threadId, BookingRequestType requestType, List<BookingStatus> statuses
    );

    @EntityGraph(attributePaths = {"patient", "healthProfile", "thread"})
    List<BookingRequest> findAllByThreadIdInAndRequestTypeAndStatusInOrderByCreatedAtDescIdDesc(
        Collection<Long> threadIds, BookingRequestType requestType, Collection<BookingStatus> statuses
    );

    @Query("SELECT b FROM BookingRequest b WHERE (b.patient.id = :userId OR b.doctor.id = :userId) AND b.requestType = :requestType AND b.status IN :statuses ORDER BY b.updatedAt DESC, b.id DESC")
    List<BookingRequest> findConsultationInboxForUser(
        @Param("userId") Long userId,
        @Param("requestType") BookingRequestType requestType,
        @Param("statuses") List<BookingStatus> statuses
    );

    @EntityGraph(attributePaths = {"patient", "doctor", "healthProfile", "appointment"})
    List<BookingRequest> findAllByOrderByCreatedAtDescIdDesc();

    @EntityGraph(attributePaths = {"patient", "doctor", "healthProfile", "appointment"})
    @Query(
        value = "SELECT b FROM BookingRequest b ORDER BY b.createdAt DESC, b.id DESC",
        countQuery = "SELECT COUNT(b) FROM BookingRequest b"
    )
    Page<BookingRequest> findPageOrderByCreatedAtDescIdDesc(Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = {"patient", "doctor", "healthProfile", "appointment"})
    @Query("SELECT b FROM BookingRequest b WHERE b.id = :bookingId")
    Optional<BookingRequest> findByIdForUpdate(@Param("bookingId") Long bookingId);

    @Override
    @EntityGraph(attributePaths = {"patient", "doctor", "healthProfile", "appointment"})
    Optional<BookingRequest> findById(Long id);

    boolean existsByDoctorIdAndScheduledAtAndStatusInAndIdNot(
        Long doctorId,
        java.time.Instant scheduledAt,
        Collection<BookingStatus> statuses,
        Long id
    );

    boolean existsByDoctorIdAndScheduledAtAndStatusIn(
        Long doctorId,
        java.time.Instant scheduledAt,
        Collection<BookingStatus> statuses
    );

    long countByDoctorIdAndRequestTypeAndStatusInAndScheduledAtGreaterThanEqualAndScheduledAtLessThan(
        Long doctorId,
        BookingRequestType requestType,
        Collection<BookingStatus> statuses,
        Instant startInclusive,
        Instant endExclusive
    );

    long countByDoctorIdAndRequestTypeAndStatusInAndScheduledAtGreaterThanEqualAndScheduledAtLessThanAndIdNot(
        Long doctorId,
        BookingRequestType requestType,
        Collection<BookingStatus> statuses,
        Instant startInclusive,
        Instant endExclusive,
        Long excludedBookingId
    );

    @Query("SELECT b.queueNumber FROM BookingRequest b "
            + "WHERE b.doctor.id = :doctorId AND b.queueDate = :queueDate "
            + "AND b.queueShift = :queueShift AND b.queueNumber IS NOT NULL "
            + "AND b.status IN :statuses AND b.id <> :excludedBookingId")
    List<Integer> findAssignedQueueNumbers(
        @Param("doctorId") Long doctorId,
        @Param("queueDate") LocalDate queueDate,
        @Param("queueShift") String queueShift,
        @Param("statuses") Collection<BookingStatus> statuses,
        @Param("excludedBookingId") Long excludedBookingId
    );

    Optional<BookingRequest> findByAppointment(Appointment appointment);
}
