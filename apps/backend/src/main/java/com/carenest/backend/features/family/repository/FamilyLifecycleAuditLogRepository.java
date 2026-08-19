package com.carenest.backend.features.family.repository;

import com.carenest.backend.features.family.entity.FamilyLifecycleAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FamilyLifecycleAuditLogRepository extends JpaRepository<FamilyLifecycleAuditLog, Long> {
}
