package com.medicare.backend.features.aichat.service;

import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.aichat.dto.request.AiChatFeedbackRequest;
import com.medicare.backend.features.aichat.dto.response.AiChatFeedbackResponse;
import com.medicare.backend.features.aichat.entity.AiChatFeedback;
import com.medicare.backend.features.aichat.entity.AiChatMessage;
import com.medicare.backend.features.aichat.entity.AiChatSession;
import com.medicare.backend.features.aichat.exception.AiChatContextMismatchException;
import com.medicare.backend.features.aichat.repository.AiChatFeedbackRepository;
import com.medicare.backend.features.aichat.repository.AiChatMessageRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiChatFeedbackServiceTest {

    @Mock
    private FamilySecurityUtil familySecurityUtil;
    @Mock
    private AiChatMessageRepository messageRepository;
    @Mock
    private AiChatFeedbackRepository feedbackRepository;
    @Mock
    private AiChatPolicyService policyService;
    @InjectMocks
    private AiChatFeedbackService service;

    private User user;
    private AiChatSession session;

    @BeforeEach
    void setUp() {
        user = User.builder().email("patient@example.test").fullName("Patient").role(Role.USER).build();
        user.setId(10L);
        session = AiChatSession.builder().user(user).status("ACTIVE").mode("GENERAL").build();
        session.setId(81L);
        when(familySecurityUtil.getCurrentUser()).thenReturn(user);
    }

    @Test
    void savesDownWithReason() {
        when(messageRepository.findById(5L)).thenReturn(Optional.of(message("ASSISTANT", session)));
        when(feedbackRepository.findByMessageIdAndUserId(5L, 10L)).thenReturn(Optional.empty());
        when(feedbackRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        AiChatFeedbackResponse response = service.submit(5L, new AiChatFeedbackRequest(
                AiChatFeedbackRequest.Rating.DOWN, AiChatFeedbackRequest.Reason.HARD_TO_UNDERSTAND));

        ArgumentCaptor<AiChatFeedback> saved = ArgumentCaptor.forClass(AiChatFeedback.class);
        verify(feedbackRepository).save(saved.capture());
        assertEquals("DOWN", saved.getValue().getRating());
        assertEquals("HARD_TO_UNDERSTAND", saved.getValue().getReason());
        assertSame(user, saved.getValue().getUser());
        assertEquals(new AiChatFeedbackResponse(5L, "DOWN", "HARD_TO_UNDERSTAND"), response);
        verify(policyService).authorizeSession(user, session);
    }

    @Test
    void secondSubmitUpdatesTheSameRow() {
        AiChatMessage message = message("ASSISTANT", session);
        AiChatFeedback existing = AiChatFeedback.builder().message(message).user(user).rating("UP").build();
        existing.setId(3L);
        when(messageRepository.findById(5L)).thenReturn(Optional.of(message));
        when(feedbackRepository.findByMessageIdAndUserId(5L, 10L)).thenReturn(Optional.of(existing));
        when(feedbackRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.submit(5L, new AiChatFeedbackRequest(AiChatFeedbackRequest.Rating.DOWN, AiChatFeedbackRequest.Reason.OTHER));

        assertEquals(3L, existing.getId());
        assertEquals("DOWN", existing.getRating());
        assertEquals("OTHER", existing.getReason());
        verify(feedbackRepository).save(existing);
    }

    @Test
    void upClearsTheReason() {
        when(messageRepository.findById(5L)).thenReturn(Optional.of(message("ASSISTANT", session)));
        when(feedbackRepository.findByMessageIdAndUserId(5L, 10L)).thenReturn(Optional.empty());
        when(feedbackRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        AiChatFeedbackResponse response = service.submit(5L,
                new AiChatFeedbackRequest(AiChatFeedbackRequest.Rating.UP, AiChatFeedbackRequest.Reason.OTHER));

        assertNull(response.reason());
    }

    @Test
    void anotherUsersMessageIsNotFound() {
        User other = User.builder().email("other@example.test").fullName("Other").role(Role.USER).build();
        other.setId(11L);
        AiChatSession otherSession = AiChatSession.builder().user(other).status("ACTIVE").mode("GENERAL").build();
        when(messageRepository.findById(5L)).thenReturn(Optional.of(message("ASSISTANT", otherSession)));

        assertThrows(ResourceNotFoundException.class, () -> service.submit(5L,
                new AiChatFeedbackRequest(AiChatFeedbackRequest.Rating.UP, null)));
        verify(feedbackRepository, never()).save(any());
    }

    @Test
    void userMessageIsNotFound() {
        when(messageRepository.findById(5L)).thenReturn(Optional.of(message("USER", session)));

        assertThrows(ResourceNotFoundException.class, () -> service.submit(5L,
                new AiChatFeedbackRequest(AiChatFeedbackRequest.Rating.UP, null)));
    }

    @Test
    void missingMessageIsNotFound() {
        when(messageRepository.findById(5L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.submit(5L,
                new AiChatFeedbackRequest(AiChatFeedbackRequest.Rating.UP, null)));
    }

    @Test
    void revokedConsentIsRefused() {
        when(messageRepository.findById(5L)).thenReturn(Optional.of(message("ASSISTANT", session)));
        doThrow(new AiChatContextMismatchException()).when(policyService).authorizeSession(user, session);

        assertThrows(AiChatContextMismatchException.class, () -> service.submit(5L,
                new AiChatFeedbackRequest(AiChatFeedbackRequest.Rating.UP, null)));
        verify(feedbackRepository, never()).save(any());
    }

    private static AiChatMessage message(String role, AiChatSession session) {
        AiChatMessage message = AiChatMessage.builder().session(session).role(role).content("Trả lời").build();
        message.setId(5L);
        return message;
    }
}
