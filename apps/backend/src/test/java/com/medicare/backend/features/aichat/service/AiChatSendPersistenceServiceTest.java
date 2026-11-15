package com.medicare.backend.features.aichat.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.features.aichat.dto.request.ChatRequest;
import com.medicare.backend.features.aichat.entity.AiChatIdempotencyRecord;
import com.medicare.backend.features.aichat.enums.ChatMode;
import com.medicare.backend.features.aichat.repository.AiChatConsentRepository;
import com.medicare.backend.features.aichat.repository.AiChatIdempotencyRecordRepository;
import com.medicare.backend.features.aichat.repository.AiChatMessageRepository;
import com.medicare.backend.features.aichat.repository.AiChatSessionRepository;
import com.medicare.backend.features.auth.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiChatSendPersistenceServiceTest {

    @Mock private AiChatIdempotencyRecordRepository idempotencyRepository;
    @Mock private AiChatSessionRepository sessionRepository;
    @Mock private AiChatMessageRepository messageRepository;
    @Mock private AiChatConsentRepository consentRepository;
    @Mock private AiChatPolicyService policyService;
    @Spy private ObjectMapper objectMapper = new ObjectMapper();
    @InjectMocks private AiChatSendPersistenceService service;

    @Test
    void anotherRequestHoldingTheSameKeyCannotStartASecondProviderCall() {
        User user = new User();
        user.setId(7L);
        ChatRequest request = new ChatRequest();
        request.setMessage("Câu hỏi synthetic");
        request.setMode(ChatMode.GENERAL);
        AiChatIdempotencyRecord existing = AiChatIdempotencyRecord.builder()
                .requestHash("request-hash")
                .status("IN_PROGRESS")
                .expiresAt(Instant.now().plusSeconds(60))
                .build();
        when(idempotencyRepository.tryCreateInProgress(
                eq(7L), eq("key-hash"), eq("request-hash"), any(Instant.class)))
                .thenReturn(0);
        when(idempotencyRepository.findByUserIdAndKeyHash(7L, "key-hash"))
                .thenReturn(Optional.of(existing));

        assertThrows(DuplicateResourceException.class, () -> service.claimAndOpen(
                user, request, null, "key-hash", "request-hash"));

        verifyNoInteractions(policyService, sessionRepository, messageRepository, consentRepository);
    }
}
