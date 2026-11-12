package com.medicare.backend.features.aichat.controller;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.aichat.dto.request.AiChatConsentGrantRequest;
import com.medicare.backend.features.aichat.dto.request.ChatRequest;
import com.medicare.backend.features.aichat.dto.response.AiChatCapabilitiesResponse;
import com.medicare.backend.features.aichat.dto.response.AiChatKnowledgeResponse;
import com.medicare.backend.features.aichat.enums.ChatMode;
import com.medicare.backend.features.aichat.service.AiChatConsentService;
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
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;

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

    @Mock
    private AiChatConsentService consentService;

    @InjectMocks
    private AiChatController aiChatController;

    @Test
    void sendMessage_rejectsWhenAiChatIsDisabledByDefault() {
        ChatRequest request = new ChatRequest();
        request.setMessage("Xin chao");
        request.setMode(ChatMode.GENERAL);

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
    void capabilitiesRemainDisabledUntilBackendV2AndApprovedDisclosuresExist() {
        AiChatCapabilitiesResponse capabilities = aiChatController.getCapabilities().getData();

        assertFalse(capabilities.featureEnabled());
        assertEquals("ai-chat-notice.v1", capabilities.noticeVersion());
        assertTrue(capabilities.availableModes().isEmpty());
        assertEquals(null, capabilities.provider());
        assertEquals(null, capabilities.region());
        assertEquals(null, capabilities.retention());
        assertEquals(null, capabilities.privacyPolicyUrl());

        ReflectionTestUtils.setField(aiChatController, "aiChatEnabled", true);
        ReflectionTestUtils.setField(aiChatController, "pythonChatV2Compatible", true);
        ReflectionTestUtils.setField(aiChatController, "disclosuresApproved", true);
        ReflectionTestUtils.setField(aiChatController, "provider", "approved-provider");
        ReflectionTestUtils.setField(aiChatController, "region", "approved-region");
        ReflectionTestUtils.setField(aiChatController, "retention", "approved-retention");
        ReflectionTestUtils.setField(aiChatController, "privacyPolicyUrl", "https://example.test/privacy");

        AiChatCapabilitiesResponse configuredButNotIntegrated = aiChatController.getCapabilities().getData();
        assertFalse(configuredButNotIntegrated.featureEnabled());
        assertTrue(configuredButNotIntegrated.availableModes().isEmpty());
    }

    @Test
    void knowledgeReturnsEmptyStaticEnvelopeWithoutInventedClinicalAdvice() {
        AiChatKnowledgeResponse knowledge = aiChatController.getKnowledge().getData();

        assertTrue(knowledge.items().isEmpty());
        assertEquals(null, knowledge.version());
        verifyNoInteractions(aiChatService, consentService);
    }

    @Test
    void sendMessage_remainsUnavailableWhenTheFlagIsSetWithoutV2Integration() {
        ReflectionTestUtils.setField(aiChatController, "aiChatEnabled", true);

        ChatRequest request = new ChatRequest();
        request.setMessage("Xin chao");
        request.setMode(ChatMode.GENERAL);
        assertThrows(BadRequestException.class,
                () -> aiChatController.sendMessage("test-key-123", request));
        verifyNoInteractions(aiChatService);
    }

    @Test
    void consentLedgerRemainsReadableAndRevocableWhileChatIsDisabled() {
        aiChatController.listConsents(null);
        aiChatController.revokeConsent(7L);

        org.mockito.Mockito.verify(consentService).list(null);
        org.mockito.Mockito.verify(consentService).revoke(7L);
    }

    @Test
    void consentGrantCannotBeCollectedBeforeChatV2IsReady() {
        ReflectionTestUtils.setField(aiChatController, "aiChatEnabled", true);

        assertThrows(BadRequestException.class,
                () -> aiChatController.grantConsent("consent-key", new AiChatConsentGrantRequest()));
        verifyNoInteractions(consentService);
    }

    @Test
    void chatRequest_failsValidationWhenMessageExceedsMaxLength() {
        ChatRequest request = new ChatRequest();
        request.setMessage("a".repeat(4001));
        request.setMode(ChatMode.GENERAL);

        Set<ConstraintViolation<ChatRequest>> violations = validator.validate(request);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("message")));
        assertTrue(violations.stream().anyMatch(v -> v.getMessage().equals("Nội dung chat không được vượt quá 4000 ký tự")));
    }

    @Test
    void chatRequest_rejectsMissingModeAndInvalidProfileBinding() {
        ChatRequest missingMode = new ChatRequest();
        missingMode.setMessage("Xin chao");
        Set<ConstraintViolation<ChatRequest>> missingModeViolations = validator.validate(missingMode);
        assertTrue(missingModeViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("mode")));

        ChatRequest profileWithoutId = new ChatRequest();
        profileWithoutId.setMessage("Xin chao");
        profileWithoutId.setMode(ChatMode.PROFILE);
        Set<ConstraintViolation<ChatRequest>> profileViolations = validator.validate(profileWithoutId);
        assertTrue(profileViolations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("modeProfileBindingValid")));

        ChatRequest generalWithProfile = new ChatRequest();
        generalWithProfile.setMessage("Xin chao");
        generalWithProfile.setMode(ChatMode.GENERAL);
        generalWithProfile.setProfileId(42L);
        assertTrue(validator.validate(generalWithProfile).stream()
                .anyMatch(v -> v.getPropertyPath().toString().equals("modeProfileBindingValid")));
    }
}
