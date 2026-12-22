package com.medicare.backend.features.aichat.service;

import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.aichat.dto.request.AiChatFeedbackRequest;
import com.medicare.backend.features.aichat.dto.response.AiChatFeedbackResponse;
import com.medicare.backend.features.aichat.entity.AiChatFeedback;
import com.medicare.backend.features.aichat.entity.AiChatMessage;
import com.medicare.backend.features.aichat.entity.AiChatSession;
import com.medicare.backend.features.aichat.repository.AiChatFeedbackRepository;
import com.medicare.backend.features.aichat.repository.AiChatMessageRepository;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/** Stores thumbs up or down on the caller's own assistant answers. */
@Service
public class AiChatFeedbackService {

    private final FamilySecurityUtil familySecurityUtil;
    private final AiChatMessageRepository messageRepository;
    private final AiChatFeedbackRepository feedbackRepository;
    private final AiChatPolicyService policyService;

    public AiChatFeedbackService(
            FamilySecurityUtil familySecurityUtil,
            AiChatMessageRepository messageRepository,
            AiChatFeedbackRepository feedbackRepository,
            AiChatPolicyService policyService) {
        this.familySecurityUtil = familySecurityUtil;
        this.messageRepository = messageRepository;
        this.feedbackRepository = feedbackRepository;
        this.policyService = policyService;
    }

    @Transactional
    public AiChatFeedbackResponse submit(Long messageId, AiChatFeedbackRequest request) {
        User user = familySecurityUtil.getCurrentUser();
        AiChatMessage message = messageRepository.findById(messageId)
                .filter(found -> "ASSISTANT".equals(found.getRole()))
                .filter(found -> found.getSession() != null && found.getSession().getUser() != null
                        && Objects.equals(found.getSession().getUser().getId(), user.getId()))
                // Someone else's message looks exactly like a missing one.
                .orElseThrow(() -> new ResourceNotFoundException("AiChatMessage", messageId));
        AiChatSession session = message.getSession();
        policyService.authorizeSession(user, session);

        String rating = request.rating().name();
        String reason = request.rating() == AiChatFeedbackRequest.Rating.DOWN && request.reason() != null
                ? request.reason().name()
                : null;
        AiChatFeedback feedback = feedbackRepository.findByMessageIdAndUserId(messageId, user.getId())
                .orElseGet(() -> AiChatFeedback.builder().message(message).user(user).build());
        feedback.setRating(rating);
        feedback.setReason(reason);
        feedbackRepository.save(feedback);
        return new AiChatFeedbackResponse(messageId, rating, reason);
    }
}
