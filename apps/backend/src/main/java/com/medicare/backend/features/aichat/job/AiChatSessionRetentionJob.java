package com.medicare.backend.features.aichat.job;

import com.medicare.backend.features.aichat.entity.AiChatSession;
import com.medicare.backend.features.aichat.repository.AiChatIdempotencyRecordRepository;
import com.medicare.backend.features.aichat.repository.AiChatMessageRepository;
import com.medicare.backend.features.aichat.repository.AiChatSessionRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class AiChatSessionRetentionJob {
    private final AiChatSessionRepository sessionRepository;
    private final AiChatMessageRepository messageRepository;
    private final AiChatIdempotencyRecordRepository idempotencyRepository;

    @Value("${app.ai.chat-history-retention-days:30}")
    private int retentionDays;

    @PostConstruct
    void validateRetentionDays() {
        if (retentionDays < 1) {
            throw new IllegalStateException("app.ai.chat-history-retention-days must be at least one day");
        }
    }

    @Scheduled(cron = "${app.ai.chat-history-retention-cron:0 20 * * * *}")
    @Transactional
    public void purgeExpiredSessions() {
        Instant cutoff = Instant.now().minus(Duration.ofDays(retentionDays));
        List<AiChatSession> expired = sessionRepository.findTop100ByUpdatedAtBeforeOrderByUpdatedAtAsc(cutoff);
        for (AiChatSession session : expired) {
            messageRepository.deleteBySessionId(session.getId());
            idempotencyRepository.deleteByConversationIdAndUserId(session.getId(), session.getUser().getId());
            sessionRepository.delete(session);
        }
        if (!expired.isEmpty()) {
            sessionRepository.flush();
            log.info("AI chat history retention completed deletedSessions={}", expired.size());
        }
    }
}
