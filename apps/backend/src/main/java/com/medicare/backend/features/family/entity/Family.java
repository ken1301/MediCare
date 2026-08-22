package com.medicare.backend.features.family.entity;

import com.medicare.backend.core.entity.BaseEntity;
import com.medicare.backend.features.auth.entity.User;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "families")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Family extends BaseEntity {

    @Column(nullable = false, length = 100)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @Column(name = "join_code", unique = true, length = 12)
    private String joinCode;

    @Column(name = "join_code_expires_at")
    private java.time.Instant joinCodeExpiresAt;
}
