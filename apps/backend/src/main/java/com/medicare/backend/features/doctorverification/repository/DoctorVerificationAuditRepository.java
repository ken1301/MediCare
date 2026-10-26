package com.medicare.backend.features.doctorverification.repository;

import com.medicare.backend.features.doctorverification.entity.DoctorVerificationAudit;
import com.medicare.backend.features.doctorverification.enums.DoctorVerificationDecision;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface DoctorVerificationAuditRepository extends JpaRepository<DoctorVerificationAudit, Long> {

    Optional<DoctorVerificationAudit> findFirstByDoctorVerificationIdOrderByDecidedAtDescIdDesc(
            Long doctorVerificationId);

    boolean existsByDoctorVerificationIdAndDecision(
            Long doctorVerificationId,
            DoctorVerificationDecision decision);

    @Query("""
            SELECT audit
              FROM DoctorVerificationAudit audit
             WHERE audit.doctorVerificationId IN :verificationIds
               AND NOT EXISTS (
                   SELECT newer.id
                     FROM DoctorVerificationAudit newer
                    WHERE newer.doctorVerificationId = audit.doctorVerificationId
                      AND (newer.decidedAt > audit.decidedAt
                           OR (newer.decidedAt = audit.decidedAt AND newer.id > audit.id))
               )
            """)
    List<DoctorVerificationAudit> findLatestByDoctorVerificationIds(
            @Param("verificationIds") Collection<Long> verificationIds);
}
