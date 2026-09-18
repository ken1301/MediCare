package com.medicare.backend.features.community.repository;

import com.medicare.backend.features.community.entity.GroupGovernanceAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface GroupGovernanceAuditLogRepository extends JpaRepository<GroupGovernanceAuditLog, Long> {
    @Query("""
            SELECT audit
            FROM GroupGovernanceAuditLog audit
            JOIN FETCH audit.actor
            LEFT JOIN FETCH audit.targetUser
            WHERE audit.group.id = :groupId
            ORDER BY audit.createdAt DESC, audit.id DESC
            """)
    java.util.List<GroupGovernanceAuditLog> findRecentByGroupIdWithUsers(
            @Param("groupId") Long groupId,
            Pageable pageable
    );

    @Query(value = """
            SELECT audit
            FROM GroupGovernanceAuditLog audit
            JOIN FETCH audit.actor
            LEFT JOIN FETCH audit.targetUser
            WHERE audit.group.id = :groupId
            ORDER BY audit.createdAt DESC, audit.id DESC
            """,
            countQuery = """
            SELECT COUNT(audit)
            FROM GroupGovernanceAuditLog audit
            WHERE audit.group.id = :groupId
            """)
    Page<GroupGovernanceAuditLog> findPageByGroupIdWithUsers(
            @Param("groupId") Long groupId,
            Pageable pageable
    );
}
