package com.medicare.backend.features.aichat.job;

import com.medicare.backend.features.aichat.entity.AiChatSession;
import com.medicare.backend.features.aichat.repository.AiChatIdempotencyRecordRepository;
import com.medicare.backend.features.aichat.repository.AiChatMessageRepository;
import com.medicare.backend.features.aichat.repository.AiChatSessionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Slf4j
@Component
@ConditionalOnProperty(name = "app.ai.chat-history-retention.enabled", havingValue = "true")
public class AiChatSessionRetentionJob {
    private final AiChatSessionRepository sessions;
    private final AiChatMessageRepository messages;
    private final AiChatIdempotencyRecordRepository claims;
    private final Duration retention;

    public AiChatSessionRetentionJob(
            AiChatSessionRepository sessions,
            AiChatMessageRepository messages,
            AiChatIdempotencyRecordRepository claims,
            @Value("${app.ai.chat-history-retention.days:30}") int retentionDays) {
        if (retentionDays < 1) {
            throw new IllegalArgumentException("AI chat history retention must be at least one day");
        }
        this.sessions = sessions;
        this.messages = messages;
        this.claims = claims;
        this.retention = Duration.ofDays(retentionDays);
    }

    @Scheduled(cron = "${app.ai.chat-history-retention.cron:0 20 * * * *}")
    @Transactional
    public void purgeExpiredSessions() {
        Instant now = Instant.now();
        Instant cutoff = now.minus(retention);
        int deleted = 0;
        for (AiChatSession session : sessions.lockExpiredHistoryBatch(cutoff, now)) {
            Long sessionId = session.getId();
            Long userId = session.getUser().getId();
            // Recheck under the session lock for a send committed during candidate selection.
            if (messages.existsBySessionIdAndCreatedAtGreaterThanEqual(sessionId, cutoff)
                    || claims.existsByConversationIdAndUserIdAndStatusAndExpiresAtAfter(
                            sessionId, userId, "IN_PROGRESS", now)) {
                continue;
            }
            claims.deleteHistoryForSession(sessionId, userId);
            messages.deleteHistoryForSession(sessionId);
            sessions.delete(session);
            deleted++;
        }
        if (deleted > 0) {
            log.info("AI chat history retention completed deletedSessions={}", deleted);
        }
    }
}
