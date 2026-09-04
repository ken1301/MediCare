package com.medicare.backend.features.chat.repository;

import com.medicare.backend.features.chat.entity.ChatMessage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "sender")
    Page<ChatMessage> findByFamilyId(Long familyId, Pageable pageable);
}
