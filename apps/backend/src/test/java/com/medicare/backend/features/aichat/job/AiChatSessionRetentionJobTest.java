package com.medicare.backend.features.aichat.job;

import com.medicare.backend.features.aichat.entity.AiChatSession;
import com.medicare.backend.features.aichat.repository.AiChatIdempotencyRecordRepository;
import com.medicare.backend.features.aichat.repository.AiChatMessageRepository;
import com.medicare.backend.features.aichat.repository.AiChatSessionRepository;
import com.medicare.backend.features.auth.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiChatSessionRetentionJobTest {
    @Mock AiChatSessionRepository sessions;
    @Mock AiChatMessageRepository messages;
    @Mock AiChatIdempotencyRecordRepository claims;

    @Test
    void purgesOnlyExpiredHistoryAndKeepsSessionsThatGainedActivityAfterSelection() {
        AiChatSession expired = session(10L);
        AiChatSession recentlyUsed = session(20L);
        AiChatSession inProgress = session(30L);
        when(sessions.lockExpiredHistoryBatch(any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(expired, recentlyUsed, inProgress));
        when(messages.existsBySessionIdAndCreatedAtGreaterThanEqual(anyLong(), any()))
                .thenAnswer(call -> Long.valueOf(20L).equals(call.getArgument(0)));
        when(claims.existsByConversationIdAndUserIdAndStatusAndExpiresAtAfter(
                anyLong(), eq(1L), eq("IN_PROGRESS"), any()))
                .thenAnswer(call -> Long.valueOf(30L).equals(call.getArgument(0)));

        new AiChatSessionRetentionJob(sessions, messages, claims, 30).purgeExpiredSessions();

        var order = inOrder(claims, messages, sessions);
        order.verify(claims).deleteHistoryForSession(10L, 1L);
        order.verify(messages).deleteHistoryForSession(10L);
        order.verify(sessions).delete(expired);
        verify(sessions, never()).delete(recentlyUsed);
        verify(sessions, never()).delete(inProgress);
    }

    @Test
    void refusesNonPositiveRetention() {
        assertThatThrownBy(() -> new AiChatSessionRetentionJob(sessions, messages, claims, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static AiChatSession session(Long id) {
        User user = new User();
        user.setId(1L);
        AiChatSession session = AiChatSession.builder().user(user).build();
        session.setId(id);
        return session;
    }
}
