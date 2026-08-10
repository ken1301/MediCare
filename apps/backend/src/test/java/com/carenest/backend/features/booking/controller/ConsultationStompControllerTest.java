package com.carenest.backend.features.booking.controller;

import com.carenest.backend.core.exception.BadRequestException;
import com.carenest.backend.features.booking.dto.request.SendConsultationMessageRequest;
import com.carenest.backend.features.booking.dto.response.ConsultationMessageResponse;
import com.carenest.backend.features.booking.service.ConsultationMessageService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class ConsultationStompControllerTest {

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @Mock
    private ConsultationMessageService consultationMessageService;

    @InjectMocks
    private ConsultationStompController controller;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void rejectedSendDoesNotBroadcastErrorToThreadTopic() {
        SendConsultationMessageRequest request = new SendConsultationMessageRequest();
        doThrow(new BadRequestException("denied"))
                .when(consultationMessageService).sendMessage(99L, request);

        UsernamePasswordAuthenticationToken principal =
                new UsernamePasswordAuthenticationToken("outsider@example.com", null);

        controller.sendConsultationMessage(99L, request, principal);

        verifyNoInteractions(messagingTemplate);
    }

    @Test
    void unexpectedSendFailureIsDeliveredOnlyToSenderQueue() {
        SendConsultationMessageRequest request = new SendConsultationMessageRequest();
        doThrow(new IllegalStateException("unexpected"))
                .when(consultationMessageService).sendMessage(99L, request);

        UsernamePasswordAuthenticationToken principal =
                new UsernamePasswordAuthenticationToken("sender@example.com", null);

        controller.sendConsultationMessage(99L, request, principal);

        verify(messagingTemplate).convertAndSendToUser(
                eq("sender@example.com"),
                eq("/queue/consultation-errors"),
                org.mockito.ArgumentMatchers.any(ConsultationMessageResponse.class)
        );
        verifyNoInteractionsExceptPrivateQueue();
    }

    private void verifyNoInteractionsExceptPrivateQueue() {
        org.mockito.Mockito.verify(messagingTemplate, org.mockito.Mockito.never())
                .convertAndSend(
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.any(ConsultationMessageResponse.class)
                );
    }
}
