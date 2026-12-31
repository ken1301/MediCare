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

    @Mock
    private com.medicare.backend.features.aichat.service.AiChatFeedbackService feedbackService;

    @org.mockito.Spy
    private com.medicare.backend.features.aichat.service.AiChatKnowledgeBase knowledgeBase =
            new com.medicare.backend.features.aichat.service.AiChatKnowledgeBase(
                    new com.fasterxml.jackson.databind.ObjectMapper());

    @org.mockito.Spy
    private com.medicare.backend.features.aichat.service.AiChatReadiness readiness =
            new com.medicare.backend.features.aichat.service.AiChatReadiness();

    @Mock
    private com.medicare.backend.features.careagent.CareAgentFeature careAgent;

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
    void capabilitiesStayDisabledUntilEveryApprovalIsConfigured() {
        AiChatCapabilitiesResponse capabilities = aiChatController.getCapabilities().getData();

        assertFalse(capabilities.featureEnabled());
        assertEquals("ai-chat-notice.v1", capabilities.noticeVersion());
        assertTrue(capabilities.availableModes().isEmpty());
        assertEquals(null, capabilities.provider());
        assertEquals(null, capabilities.region());
        assertEquals(null, capabilities.retention());
        assertEquals(null, capabilities.privacyPolicyUrl());

        ReflectionTestUtils.setField(readiness, "aiChatEnabled", true);
        ReflectionTestUtils.setField(readiness, "pythonChatV2Compatible", true);
        ReflectionTestUtils.setField(readiness, "disclosuresApproved", true);
        ReflectionTestUtils.setField(readiness, "provider", "approved-provider");
        ReflectionTestUtils.setField(readiness, "region", "approved-region");
        ReflectionTestUtils.setField(readiness, "retention", "approved-retention");
        ReflectionTestUtils.setField(readiness, "privacyPolicyUrl", "http://example.test/privacy");

        AiChatCapabilitiesResponse insecurePolicyUrl = aiChatController.getCapabilities().getData();
        assertFalse(insecurePolicyUrl.featureEnabled());
        assertTrue(insecurePolicyUrl.availableModes().isEmpty());

        ReflectionTestUtils.setField(readiness, "privacyPolicyUrl", "https://example.test/privacy");

        AiChatCapabilitiesResponse ready = aiChatController.getCapabilities().getData();
        assertTrue(ready.featureEnabled());
        assertEquals(java.util.List.of(ChatMode.GENERAL, ChatMode.PROFILE), ready.availableModes());
        assertEquals("approved-provider", ready.provider());
        assertEquals("https://example.test/privacy", ready.privacyPolicyUrl());
    }

    @Test
    void capabilitiesListAgentOnlyWhenItsFlagIsOn() {
        org.mockito.Mockito.lenient().when(careAgent.isEnabled()).thenReturn(true);
        assertTrue(aiChatController.getCapabilities().getData().availableModes().isEmpty());

        ReflectionTestUtils.setField(readiness, "aiChatEnabled", true);
        ReflectionTestUtils.setField(readiness, "pythonChatV2Compatible", true);
        ReflectionTestUtils.setField(readiness, "disclosuresApproved", true);
        ReflectionTestUtils.setField(readiness, "provider", "approved-provider");
        ReflectionTestUtils.setField(readiness, "region", "approved-region");
        ReflectionTestUtils.setField(readiness, "retention", "approved-retention");
        ReflectionTestUtils.setField(readiness, "privacyPolicyUrl", "https://example.test/privacy");

        assertEquals(java.util.List.of(ChatMode.GENERAL, ChatMode.PROFILE, ChatMode.AGENT),
                aiChatController.getCapabilities().getData().availableModes());

        org.mockito.Mockito.when(careAgent.isEnabled()).thenReturn(false);
        assertEquals(java.util.List.of(ChatMode.GENERAL, ChatMode.PROFILE),
                aiChatController.getCapabilities().getData().availableModes());
    }

    @Test
    void knowledgeListsTheCuratedEntriesWithSourcesWithoutCallingAi() {
        AiChatKnowledgeResponse knowledge = aiChatController.getKnowledge().getData();

        assertFalse(knowledge.items().isEmpty());
        assertEquals(knowledgeBase.version(), knowledge.version());
        knowledge.items().forEach(item -> {
            assertTrue(item.ref().startsWith("kb:"));
            assertEquals("KNOWLEDGE", item.kind());
            assertTrue(item.url().startsWith("https://"));
        });
        verifyNoInteractions(aiChatService, consentService);
    }

    @Test
    void sendMessage_remainsUnavailableWhenOnlyTheFeatureFlagIsSet() {
        ReflectionTestUtils.setField(readiness, "aiChatEnabled", true);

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
        ReflectionTestUtils.setField(readiness, "aiChatEnabled", true);

        assertThrows(BadRequestException.class,
                () -> aiChatController.grantConsent("consent-key", new AiChatConsentGrantRequest()));
        verifyNoInteractions(consentService);
    }

    @Test
    void everyPathAndQueryParameterIsNamedExplicitly() {
        // The packaged jar is not compiled with -parameters, so an unnamed
        // binding fails at runtime (this broke consent revocation).
        for (java.lang.reflect.Method method : AiChatController.class.getDeclaredMethods()) {
            for (java.lang.reflect.Parameter parameter : method.getParameters()) {
                org.springframework.web.bind.annotation.PathVariable path =
                        parameter.getAnnotation(org.springframework.web.bind.annotation.PathVariable.class);
                if (path != null) {
                    assertFalse(path.value().isBlank() && path.name().isBlank(),
                            method.getName() + " has an unnamed @PathVariable");
                }
                org.springframework.web.bind.annotation.RequestParam query =
                        parameter.getAnnotation(org.springframework.web.bind.annotation.RequestParam.class);
                if (query != null) {
                    assertFalse(query.value().isBlank() && query.name().isBlank(),
                            method.getName() + " has an unnamed @RequestParam");
                }
            }
        }
    }

    @Test
    void feedbackRequiresARating() {
        var violations = validator.validate(
                new com.medicare.backend.features.aichat.dto.request.AiChatFeedbackRequest(null, null));
        assertFalse(violations.isEmpty());
    }

    @Test
    void feedbackIsRefusedWhileChatIsDisabled() {
        assertThrows(BadRequestException.class, () -> aiChatController.submitFeedback(5L,
                new com.medicare.backend.features.aichat.dto.request.AiChatFeedbackRequest(
                        com.medicare.backend.features.aichat.dto.request.AiChatFeedbackRequest.Rating.UP, null)));
        verifyNoInteractions(feedbackService);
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

    @Test
    void chatSendRejectsAgentMode() {
        ChatRequest agent = new ChatRequest();
        agent.setMessage("Xin chao");
        agent.setMode(ChatMode.AGENT);
        agent.setProfileId(42L);

        assertTrue(validator.validate(agent).stream()
                .anyMatch(v -> v.getPropertyPath().toString().equals("modeProfileBindingValid")));
    }
}
