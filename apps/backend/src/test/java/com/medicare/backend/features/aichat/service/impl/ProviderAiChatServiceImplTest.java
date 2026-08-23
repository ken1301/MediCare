package com.medicare.backend.features.aichat.service.impl;

import com.medicare.backend.core.exception.RateLimitExceededException;
import com.medicare.backend.core.exception.UpstreamServiceException;
import com.medicare.backend.features.ai.AiGatewayClient;
import com.medicare.backend.features.ai.AiQuotaService;
import com.medicare.backend.features.aichat.dto.request.ChatRequest;
import com.medicare.backend.features.aichat.dto.response.ChatResponse;
import com.medicare.backend.features.aichat.entity.AiChatMessage;
import com.medicare.backend.features.aichat.entity.AiChatSession;
import com.medicare.backend.features.aichat.repository.AiChatMessageRepository;
import com.medicare.backend.features.aichat.repository.AiChatSessionRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProviderAiChatServiceImplTest {

    @Mock
    private FamilySecurityUtil familySecurityUtil;

    @Mock
    private AiChatSessionRepository sessionRepository;

    @Mock
    private AiChatMessageRepository messageRepository;

    @Mock
    private AiGatewayClient aiGatewayClient;

    @Mock
    private AiQuotaService aiQuotaService;

    private ProviderAiChatServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ProviderAiChatServiceImpl(
                familySecurityUtil,
                sessionRepository,
                messageRepository,
                aiGatewayClient,
                aiQuotaService
        );
    }

    @Test
    void sendMessage_createsSessionPersistsMessagesAndCallsAiGateway() {
        User user = User.builder()
                .email("patient@example.test")
                .passwordHash("hash")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        user.setId(10L);
        AiChatSession savedSession = AiChatSession.builder()
                .user(user)
                .title("Con toi bi sot")
                .status("ACTIVE")
                .build();
        savedSession.setId(77L);
        ChatRequest request = new ChatRequest();
        request.setMessage("Con toi bi sot nen lam gi?");

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        when(sessionRepository.findByUserIdAndStatus(10L, "ACTIVE")).thenReturn(Optional.empty());
        when(sessionRepository.save(any(AiChatSession.class))).thenReturn(savedSession);
        when(aiGatewayClient.chat(request.getMessage(), 77L)).thenReturn(ChatResponse.builder()
                .reply("Theo doi nhiet do va hoi bac si neu sot cao.")
                .conversationId(77L)
                .build());

        ChatResponse response = service.sendMessage(request);

        assertEquals("Theo doi nhiet do va hoi bac si neu sot cao.", response.getReply());
        assertEquals(77L, response.getConversationId());

        InOrder inOrder = inOrder(familySecurityUtil, aiQuotaService, sessionRepository, messageRepository, aiGatewayClient);
        inOrder.verify(familySecurityUtil).getCurrentUser();
        inOrder.verify(aiQuotaService).checkQuota(10L, "chat");
        inOrder.verify(sessionRepository).findByUserIdAndStatus(10L, "ACTIVE");
        inOrder.verify(sessionRepository).save(any(AiChatSession.class));
        inOrder.verify(messageRepository).save(any(AiChatMessage.class));
        inOrder.verify(aiGatewayClient).chat(request.getMessage(), 77L);

        ArgumentCaptor<AiChatMessage> messageCaptor = ArgumentCaptor.forClass(AiChatMessage.class);
        verify(messageRepository, org.mockito.Mockito.times(2)).save(messageCaptor.capture());
        assertEquals("USER", messageCaptor.getAllValues().get(0).getRole());
        assertEquals("ASSISTANT", messageCaptor.getAllValues().get(1).getRole());
    }

    @Test
    void sendMessage_enforcesQuotaBeforeSessionCreationOrMessageSaving_onExceeded() {
        User user = User.builder()
                .email("patient@example.test")
                .passwordHash("hash")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        user.setId(10L);
        ChatRequest request = new ChatRequest();
        request.setMessage("Message");

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        doThrow(new RateLimitExceededException("Rate limit exceeded"))
                .when(aiQuotaService).checkQuota(10L, "chat");

        assertThrows(RateLimitExceededException.class, () -> service.sendMessage(request));

        verify(aiQuotaService).checkQuota(10L, "chat");
        verifyNoInteractions(sessionRepository);
        verifyNoInteractions(messageRepository);
        verifyNoInteractions(aiGatewayClient);
    }

    @Test
    void sendMessage_redisError_failsClosedWithoutChatSideEffects() {
        User user = User.builder()
                .email("patient@example.test")
                .passwordHash("hash")
                .fullName("Patient")
                .role(Role.USER)
                .build();
        user.setId(10L);
        ChatRequest request = new ChatRequest();
        request.setMessage("Message");

        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
        doThrow(new UpstreamServiceException("Không thể xác thực giới hạn sử dụng AI. Vui lòng thử lại sau."))
                .when(aiQuotaService).checkQuota(10L, "chat");

        assertThrows(UpstreamServiceException.class, () -> service.sendMessage(request));

        verify(aiQuotaService).checkQuota(10L, "chat");
        verifyNoInteractions(sessionRepository);
        verifyNoInteractions(messageRepository);
        verifyNoInteractions(aiGatewayClient);
    }
}
