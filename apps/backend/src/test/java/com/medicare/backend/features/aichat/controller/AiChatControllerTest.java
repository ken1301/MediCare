package com.medicare.backend.features.aichat.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.aichat.dto.request.ChatRequest;
import com.medicare.backend.features.aichat.dto.response.ChatResponse;
import com.medicare.backend.features.aichat.service.AiChatService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiChatControllerTest {

    @Mock
    private AiChatService aiChatService;

    @InjectMocks
    private AiChatController aiChatController;

    @Test
    void sendMessage_rejectsWhenAiChatIsDisabledByDefault() {
        ChatRequest request = new ChatRequest();
        request.setMessage("Xin chao");

        assertThrows(BadRequestException.class, () -> aiChatController.sendMessage(request));

        verifyNoInteractions(aiChatService);
    }

    @Test
    void getSessionMessages_rejectsWhenAiChatIsDisabledByDefault() {
        assertThrows(
                BadRequestException.class,
                () -> aiChatController.getSessionMessages(1L, PageRequest.of(0, 10))
        );

        verifyNoInteractions(aiChatService);
    }

    @Test
    void sendMessage_forwardsIdempotencyKeyHeaderToService() {
        ReflectionTestUtils.setField(aiChatController, "aiChatEnabled", true);

        ChatRequest request = new ChatRequest();
        request.setMessage("Xin chao");
        ChatResponse expectedResponse = ChatResponse.builder()
                .reply("Phản hồi từ AI")
                .conversationId(100L)
                .build();

        when(aiChatService.sendMessage(request, "test-key-123")).thenReturn(expectedResponse);

        ResponseEntity<ApiResponse<ChatResponse>> responseEntity = aiChatController.sendMessage("test-key-123", request);

        assertNotNull(responseEntity.getBody());
        assertEquals(expectedResponse, responseEntity.getBody().getData());
        verify(aiChatService).sendMessage(request, "test-key-123");
    }
}
