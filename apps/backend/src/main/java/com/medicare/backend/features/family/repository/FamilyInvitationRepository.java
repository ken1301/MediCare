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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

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

    @EntityGraph(attributePaths = {"family", "sender"})
    @Query(value = """
            select invitation
            from FamilyInvitation invitation
            where invitation.sender.id = :senderId
              and (invitation.status <> :pending or invitation.expiresAt > :now)
            order by invitation.createdAt desc, invitation.id desc
            """,
            countQuery = """
            select count(invitation)
            from FamilyInvitation invitation
            where invitation.sender.id = :senderId
              and (invitation.status <> :pending or invitation.expiresAt > :now)
            """)
    Page<FamilyInvitation> findSentInvitationsPage(
            @Param("senderId") Long senderId,
            @Param("pending") InvitationStatus pending,
            @Param("now") Instant now,
            Pageable pageable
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

    @EntityGraph(attributePaths = {"family", "sender"})
    @Query(value = """
            select invitation
            from FamilyInvitation invitation
            where (invitation.recipient.id = :userId
               or lower(invitation.recipientEmail) = lower(:email))
              and (invitation.status <> :pending or invitation.expiresAt > :now)
            order by invitation.createdAt desc, invitation.id desc
            """,
            countQuery = """
            select count(invitation)
            from FamilyInvitation invitation
            where (invitation.recipient.id = :userId
               or lower(invitation.recipientEmail) = lower(:email))
              and (invitation.status <> :pending or invitation.expiresAt > :now)
            """)
    Page<FamilyInvitation> findReceivedInvitationsPage(
            @Param("userId") Long userId,
            @Param("email") String email,
            @Param("pending") InvitationStatus pending,
            @Param("now") Instant now,
            Pageable pageable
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
