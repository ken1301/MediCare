package com.medicare.backend.features.family.repository;

import com.medicare.backend.features.family.entity.FamilyInvitation;
import com.medicare.backend.features.family.enums.InvitationStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;

@Repository
public interface FamilyInvitationRepository extends JpaRepository<FamilyInvitation, Long> {
    @EntityGraph(attributePaths = {"family", "sender"})
    List<FamilyInvitation> findAllBySender_IdOrderByCreatedAtDesc(Long senderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select invitation from FamilyInvitation invitation where invitation.id = :invitationId")
    Optional<FamilyInvitation> findByIdForUpdate(@Param("invitationId") Long invitationId);

    boolean existsByFamily_IdAndRecipientEmailIgnoreCaseAndStatus(
            Long familyId,
            String recipientEmail,
            InvitationStatus status
    );

    @EntityGraph(attributePaths = {"family", "sender"})
    @Query("""
            select invitation
            from FamilyInvitation invitation
            where invitation.recipient.id = :userId
               or lower(invitation.recipientEmail) = lower(:email)
            order by invitation.createdAt desc
            """)
    List<FamilyInvitation> findReceivedInvitations(
            @Param("userId") Long userId,
            @Param("email") String email
    );
}
