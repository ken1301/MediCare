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
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface DoctorVerificationRepository extends JpaRepository<DoctorVerification, Long> {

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

    @EntityGraph(attributePaths = "user")
    @Query(
        value = "SELECT v FROM DoctorVerification v JOIN v.user u " +
                "WHERE v.status = :status AND u.role = :role AND u.isActive = true " +
                "ORDER BY v.updatedAt DESC, v.id DESC",
        countQuery = "SELECT COUNT(v) FROM DoctorVerification v JOIN v.user u " +
                "WHERE v.status = :status AND u.role = :role AND u.isActive = true"
    )
    Page<DoctorVerification> findPageByStatusAndUserRoleAndUserActive(
        @Param("status") VerificationStatus status,
        @Param("role") Role role,
        Pageable pageable
    );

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
