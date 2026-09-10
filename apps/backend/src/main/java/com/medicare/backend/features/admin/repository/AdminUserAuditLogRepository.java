package com.medicare.backend.features.admin.repository;

import com.medicare.backend.features.admin.entity.AdminUserAuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface AdminUserAuditLogRepository extends JpaRepository<AdminUserAuditLog, Long> {
    @Query("""
            SELECT audit
            FROM AdminUserAuditLog audit
            JOIN FETCH audit.actor
            JOIN FETCH audit.targetUser
            ORDER BY audit.createdAt DESC
            """)
    List<AdminUserAuditLog> findTop20WithUsersByOrderByCreatedAtDesc();

    @Query(value = """
            SELECT audit
            FROM AdminUserAuditLog audit
            JOIN FETCH audit.actor
            JOIN FETCH audit.targetUser
            ORDER BY audit.createdAt DESC, audit.id DESC
            """,
            countQuery = "SELECT COUNT(audit) FROM AdminUserAuditLog audit")
    Page<AdminUserAuditLog> findPageWithUsersByOrderByCreatedAtDesc(Pageable pageable);
}
