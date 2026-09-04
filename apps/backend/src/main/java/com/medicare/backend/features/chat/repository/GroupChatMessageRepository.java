package com.medicare.backend.features.chat.repository;

import com.medicare.backend.features.chat.entity.GroupChatMessage;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GroupChatMessageRepository extends JpaRepository<GroupChatMessage, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select message from GroupChatMessage message join fetch message.group where message.id = :messageId")
    java.util.Optional<GroupChatMessage> findByIdForUpdate(@Param("messageId") Long messageId);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "sender")
    Page<GroupChatMessage> findByGroupId(Long groupId, Pageable pageable);
    List<GroupChatMessage> findAllByGroupId(Long groupId);
}
