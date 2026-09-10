package com.medicare.backend.features.auth.repository;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.email = :email")
    Optional<User> findByEmailForUpdate(@Param("email") String email);
    boolean existsByEmail(String email);
    Optional<User> findByVerificationToken(String token);
    Optional<User> findByResetPasswordToken(String token);
    List<User> findAllByRoleOrderByCreatedAtDesc(Role role);
    org.springframework.data.domain.Page<User> findByRoleOrderByCreatedAtDescIdDesc(
            Role role,
            org.springframework.data.domain.Pageable pageable
    );
    long countByRole(Role role);
    long countByRoleAndIsActiveTrue(Role role);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id IN :ids ORDER BY u.id ASC")
    List<User> findAllByIdInOrderByIdAscForUpdate(@Param("ids") Collection<Long> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    org.springframework.data.domain.Page<User> findByEmailContainingIgnoreCaseOrFullNameContainingIgnoreCase(String email, String fullName, org.springframework.data.domain.Pageable pageable);
    long countByCreatedAtBefore(Instant dateTime);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE User u SET u.resetPasswordToken = NULL, u.resetPasswordExpiry = NULL WHERE u.resetPasswordExpiry <= :cutoff")
    int clearExpiredResetPasswordTokens(@Param("cutoff") Instant cutoff);
}
