package com.medicare.backend.features.aichat.repository;

import com.medicare.backend.features.aichat.entity.AiChatFeedback;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AiChatFeedbackRepository extends JpaRepository<AiChatFeedback, Long> {
    Optional<AiChatFeedback> findByMessageIdAndUserId(Long messageId, Long userId);
}
