package com.medicare.backend.features.doctorverification.repository;

import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.auth.enums.Role;
import org.springframework.data.domain.Page;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface DoctorVerificationRepository extends JpaRepository<DoctorVerification, Long> {

    String CURRENT_APPROVAL_AUDIT_CLAUSE = " AND EXISTS (" +
            "SELECT audit.id FROM DoctorVerificationAudit audit " +
            "WHERE audit.doctorVerificationId = v.id " +
            "AND audit.decision = com.medicare.backend.features.doctorverification.enums.DoctorVerificationDecision.APPROVED " +
            "AND audit.reviewMethod = 'UPLOADED_DOCUMENTS' AND audit.reviewerUserId IS NOT NULL " +
            "AND audit.evidenceDocumentUrl = v.documentUrl " +
            "AND audit.evidenceCertificationNumber = v.certificationNumber " +
            "AND audit.evidenceSpecialty = v.specialty " +
            "AND audit.evidenceHospitalName = v.hospitalName " +
            "AND (audit.credentialValidUntil = v.credentialValidUntil " +
                 "OR (audit.credentialValidUntil IS NULL AND v.credentialValidUntil IS NULL)) " +
            "AND audit.credentialNoExpiryConfirmed = v.credentialNoExpiryConfirmed " +
            "AND (audit.credentialNoExpiryReason = v.credentialNoExpiryReason " +
                 "OR (audit.credentialNoExpiryReason IS NULL AND v.credentialNoExpiryReason IS NULL)) " +
            "AND NOT EXISTS (SELECT newer.id FROM DoctorVerificationAudit newer " +
                "WHERE newer.doctorVerificationId = audit.doctorVerificationId " +
                "AND (newer.decidedAt > audit.decidedAt " +
                     "OR (newer.decidedAt = audit.decidedAt AND newer.id > audit.id)))" +
            ") ";

    @EntityGraph(attributePaths = "user")
    Optional<DoctorVerification> findByUserId(Long userId);

    @EntityGraph(attributePaths = "user")
    List<DoctorVerification> findAllByUserIdIn(Collection<Long> userIds);

    Optional<DoctorVerification> findFirstByDocumentUrlEndingWith(String suffix);

    boolean existsByUserIdAndStatus(Long userId, VerificationStatus status);

    @EntityGraph(attributePaths = "user")
    List<DoctorVerification> findAllByStatusOrderByCreatedAtAsc(VerificationStatus status);

    @EntityGraph(attributePaths = "user")
    Page<DoctorVerification> findPageByStatusOrderByCreatedAtAscIdAsc(
            VerificationStatus status,
            Pageable pageable
    );

    @EntityGraph(attributePaths = "user")
    List<DoctorVerification> findAllByStatusOrderByUpdatedAtDesc(VerificationStatus status);

    @Query("""
            SELECT v
              FROM DoctorVerification v JOIN FETCH v.user u
             WHERE v.status = :status
               AND u.role = :role
               AND u.isActive = true
               AND v.documentUrl IS NOT NULL
               AND v.documentPurgedAt IS NULL
               AND ((v.credentialValidUntil IS NOT NULL AND v.credentialValidUntil >= :today)
                    OR (v.credentialValidUntil IS NULL
                        AND v.credentialNoExpiryConfirmed = true
                        AND v.credentialNoExpiryReason IS NOT NULL
                        AND trim(v.credentialNoExpiryReason) <> ''))
            """ + CURRENT_APPROVAL_AUDIT_CLAUSE + """
             ORDER BY v.updatedAt DESC, v.id DESC
            """)
    List<DoctorVerification> findEligibleDoctors(
            @Param("status") VerificationStatus status,
            @Param("role") Role role,
            @Param("today") LocalDate today);

    @EntityGraph(attributePaths = "user")
    @Query(
        value = "SELECT v FROM DoctorVerification v JOIN v.user u " +
                "WHERE v.status = :status AND u.role = :role AND u.isActive = true " +
                "AND v.documentUrl IS NOT NULL AND v.documentPurgedAt IS NULL " +
                "AND ((v.credentialValidUntil IS NOT NULL AND v.credentialValidUntil >= :today) " +
                "OR (v.credentialValidUntil IS NULL AND v.credentialNoExpiryConfirmed = true " +
                "AND v.credentialNoExpiryReason IS NOT NULL AND trim(v.credentialNoExpiryReason) <> '')) " +
                CURRENT_APPROVAL_AUDIT_CLAUSE +
                "ORDER BY v.updatedAt DESC, v.id DESC",
        countQuery = "SELECT COUNT(v) FROM DoctorVerification v JOIN v.user u " +
                "WHERE v.status = :status AND u.role = :role AND u.isActive = true " +
                "AND v.documentUrl IS NOT NULL AND v.documentPurgedAt IS NULL " +
                "AND ((v.credentialValidUntil IS NOT NULL AND v.credentialValidUntil >= :today) " +
                "OR (v.credentialValidUntil IS NULL AND v.credentialNoExpiryConfirmed = true " +
                "AND v.credentialNoExpiryReason IS NOT NULL AND trim(v.credentialNoExpiryReason) <> ''))" +
                CURRENT_APPROVAL_AUDIT_CLAUSE
    )
    Page<DoctorVerification> findPageByStatusAndUserRoleAndUserActive(
        @Param("status") VerificationStatus status,
        @Param("role") Role role,
        @Param("today") LocalDate today,
        Pageable pageable
    );

    @Query("SELECT v.id FROM DoctorVerification v " +
            "WHERE v.status = :status AND v.credentialValidUntil IS NOT NULL " +
            "AND v.credentialValidUntil < :today ORDER BY v.id ASC")
    List<Long> findExpiredCredentialIds(
            @Param("status") VerificationStatus status,
            @Param("today") LocalDate today);

    long countByStatus(VerificationStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM DoctorVerification v WHERE v.id = :id")
    Optional<DoctorVerification> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT v.id FROM DoctorVerification v " +
            "WHERE v.status = :status AND v.documentUrl IS NOT NULL AND v.updatedAt < :cutoff " +
            "AND v.cleanupAttempts < :maxAttempts " +
            "AND (v.cleanupLastAttemptAt IS NULL OR v.cleanupLastAttemptAt < :retryBefore) " +
            "ORDER BY v.updatedAt ASC, v.id ASC")
    List<Long> findExpiredRejectedIds(
            @Param("status") VerificationStatus status,
            @Param("cutoff") Instant cutoff,
            @Param("maxAttempts") int maxAttempts,
            @Param("retryBefore") Instant retryBefore,
            Pageable pageable
    );
}
