package com.medicare.backend.features.family.repository;

import com.medicare.backend.features.family.entity.FamilyInvitation;
import com.medicare.backend.features.family.enums.InvitationStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Modifying;

@Repository
public interface FamilyInvitationRepository extends JpaRepository<FamilyInvitation, Long> {
    @EntityGraph(attributePaths = {"family", "sender"})
    @Query("""
            select invitation
            from FamilyInvitation invitation
            where invitation.sender.id = :senderId
              and (invitation.status <> :pending or invitation.expiresAt > :now)
            order by invitation.createdAt desc
            """)
    List<FamilyInvitation> findAllBySenderIdForDisplay(
            @Param("senderId") Long senderId,
            @Param("pending") InvitationStatus pending,
            @Param("now") Instant now
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select invitation from FamilyInvitation invitation where invitation.id = :invitationId")
    Optional<FamilyInvitation> findByIdForUpdate(@Param("invitationId") Long invitationId);

    boolean existsByFamily_IdAndRecipientEmailIgnoreCaseAndStatusAndExpiresAtAfter(
            Long familyId,
            String recipientEmail,
            InvitationStatus status,
            Instant now
    );

    @EntityGraph(attributePaths = {"family", "sender"})
    @Query("""
            select invitation
            from FamilyInvitation invitation
            where (invitation.recipient.id = :userId
               or lower(invitation.recipientEmail) = lower(:email))
              and (invitation.status <> :pending or invitation.expiresAt > :now)
            order by invitation.createdAt desc
            """)
    List<FamilyInvitation> findReceivedInvitations(
            @Param("userId") Long userId,
            @Param("email") String email,
            @Param("pending") InvitationStatus pending,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update FamilyInvitation invitation
               set invitation.status = :expired
             where invitation.status = :pending
               and invitation.expiresAt <= :now
            """)
    int markPendingInvitationsExpired(
            @Param("now") Instant now,
            @Param("pending") InvitationStatus pending,
            @Param("expired") InvitationStatus expired
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            delete from FamilyInvitation invitation
             where invitation.status = :expired
               and invitation.expiresAt <= :purgeBefore
            """)
    int purgeExpiredInvitations(
            @Param("purgeBefore") Instant purgeBefore,
            @Param("expired") InvitationStatus expired
    );
}
