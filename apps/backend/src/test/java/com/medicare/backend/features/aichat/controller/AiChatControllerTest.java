package com.medicare.backend.features.aichat.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.aichat.dto.request.ChatRequest;
import com.medicare.backend.features.aichat.dto.response.ChatResponse;
import com.medicare.backend.features.aichat.service.AiChatService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiChatControllerTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @Mock
    private AiChatService aiChatService;

    @InjectMocks
    private AiChatController aiChatController;

    @Test
    void sendMessage_rejectsWhenAiChatIsDisabledByDefault() {
        ChatRequest request = new ChatRequest();
        request.setMessage("Xin chao");
        request.setConsentGiven(true);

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
        request.setConsentGiven(true);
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

    @Test
    void chatRequest_failsValidationWhenMessageExceedsMaxLength() {
        ChatRequest request = new ChatRequest();
        request.setMessage("a".repeat(4001));
        request.setConsentGiven(true);

        Set<ConstraintViolation<ChatRequest>> violations = validator.validate(request);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("message")));
        assertTrue(violations.stream().anyMatch(v -> v.getMessage().equals("Nội dung chat không được vượt quá 4000 ký tự")));
    }

    @Test
    void chatRequest_failsValidationWhenConsentMissingOrFalse() {
        ChatRequest falseConsentRequest = new ChatRequest();
        falseConsentRequest.setMessage("Xin chao");
        falseConsentRequest.setConsentGiven(false);

        Set<ConstraintViolation<ChatRequest>> falseViolations = validator.validate(falseConsentRequest);
        assertFalse(falseViolations.isEmpty());
        assertTrue(falseViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("consentGiven")));

        ChatRequest missingConsentRequest = new ChatRequest();
        missingConsentRequest.setMessage("Xin chao");

        Set<ConstraintViolation<ChatRequest>> missingViolations = validator.validate(missingConsentRequest);
        assertFalse(missingViolations.isEmpty());
        assertTrue(missingViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("consentGiven")));
    }
}
