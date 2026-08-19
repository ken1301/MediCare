package com.carenest.backend.features.family.entity;

import com.carenest.backend.core.entity.BaseEntity;
import com.carenest.backend.features.auth.entity.User;
import com.carenest.backend.features.family.enums.FamilyLifecycleAction;
import com.carenest.backend.features.family.enums.FamilyRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "family_lifecycle_audit_logs")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FamilyLifecycleAuditLog extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "family_id", nullable = false)
    private Family family;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_user_id", nullable = false)
    private User actor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_user_id")
    private User targetUser;

    @Column(name = "invitation_id")
    private Long invitationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private FamilyLifecycleAction action;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_role", length = 20)
    private FamilyRole previousRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_role", length = 20)
    private FamilyRole newRole;
}
