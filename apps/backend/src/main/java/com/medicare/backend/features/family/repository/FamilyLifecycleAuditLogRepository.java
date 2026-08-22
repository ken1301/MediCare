package com.medicare.backend.features.family.repository;

import com.medicare.backend.features.family.entity.FamilyLifecycleAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FamilyLifecycleAuditLogRepository extends JpaRepository<FamilyLifecycleAuditLog, Long> {
}
