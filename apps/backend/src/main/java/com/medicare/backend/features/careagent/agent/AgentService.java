package com.medicare.backend.features.careagent.agent;

import com.medicare.backend.core.exception.DependencyUnavailableException;
import com.medicare.backend.features.ai.AiQuotaService;
import com.medicare.backend.features.aichat.entity.AiChatMessage;
import com.medicare.backend.features.aichat.entity.AiChatSession;
import com.medicare.backend.features.aichat.enums.ChatMode;
import com.medicare.backend.features.aichat.exception.AiChatContextMismatchException;
import com.medicare.backend.features.aichat.repository.AiChatMessageRepository;
import com.medicare.backend.features.aichat.repository.AiChatSessionRepository;
import com.medicare.backend.features.aichat.service.AiChatAuthorization;
import com.medicare.backend.features.aichat.service.AiChatEmergencyGuard;
import com.medicare.backend.features.aichat.service.AiChatInputSanitizer;
import com.medicare.backend.features.aichat.service.AiChatPolicyService;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.careagent.agent.run.AgentRun;
import com.medicare.backend.features.careagent.agent.run.AgentRunResult;
import com.medicare.backend.features.careagent.agent.run.AgentRunStore;
import com.medicare.backend.features.careagent.agent.run.OpenedRun;
import com.medicare.backend.features.careagent.dto.AgentMessageRequest;
import com.medicare.backend.features.careagent.dto.AgentRunResponse;
import com.medicare.backend.features.family.context.FamilyRequestContext;
import com.medicare.backend.features.family.util.FamilySecurityUtil;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.RejectedExecutionException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Accepts a question, answers an emergency at once, and hands everything else to a background thread. */
@Service
@RequiredArgsConstructor
public class AgentService {

    private final FamilySecurityUtil familySecurityUtil;
    private final AiChatPolicyService policy;
    private final AiChatInputSanitizer sanitizer;
    private final AiChatEmergencyGuard emergencyGuard;
    private final AiQuotaService quota;
    private final AgentRunStore store;
    private final AgentTurnRunner turns;
    private final AgentContextRunner background;
    private final AiChatSessionRepository sessions;
    private final AiChatMessageRepository messages;

    public AgentRunResponse send(AgentMessageRequest request, String idempotencyKey) {
        User user = familySecurityUtil.getCurrentUser();
        AiChatAuthorization authorization = policy.authorizeRequest(user, ChatMode.AGENT, request.profileId());
        useFamily(authorization.familyId());
        String question = sanitizer.sanitize(request.message()).text();
        String keyHash = sha256(idempotencyKey);
        String requestHash = sha256(request.profileId() + "|" + request.conversationId() + "|"
                + request.prescriptionDraftId() + "|" + request.message());

        Optional<AgentRun> earlier = store.findReplay(user.getId(), keyHash, requestHash);
        if (earlier.isPresent()) {
            return checkedResponse(user, earlier.get());
        }
        // Before the quota: running out of questions must never hide a warning.
        if (emergencyGuard.isEmergency(question)) {
            return response(store.answerEmergency(user, request, authorization, keyHash, requestHash, question,
                    AiChatEmergencyGuard.EMERGENCY_REPLY, new AgentRunResult(List.of(), true, true, false, List.of())));
        }
        quota.checkQuota(user.getId(), AiQuotaService.OPERATION_CHAT);

        OpenedRun opened = store.open(user, request, authorization, keyHash, requestHash);
        if (opened.replayed()) {
            return checkedResponse(user, opened.run());
        }
        try {
            background.submit(() -> turns.run(user, opened.run().getId(), opened.session(), question));
        } catch (RejectedExecutionException full) {
            store.fail(opened.run().getId(), "BUSY", List.of());
            throw new DependencyUnavailableException("Trợ lý đang bận. Vui lòng thử lại sau ít phút.", full);
        }
        return response(opened.run());
    }

    public AgentRunResponse get(Long runId) {
        User user = familySecurityUtil.getCurrentUser();
        return checkedResponse(user, store.get(runId, user.getId()));
    }

    public AgentRunResponse cancel(Long runId) {
        User user = familySecurityUtil.getCurrentUser();
        return checkedResponse(user, store.cancel(runId, user.getId()));
    }

    /** An answer may contain health data, so it is only shown while consent and access still hold. */
    private AgentRunResponse checkedResponse(User user, AgentRun run) {
        boolean onlyAWarning = run.getResult() != null && run.getResult().needsEmergency();
        if (run.getMessageId() != null && !onlyAWarning) {
            AiChatSession session = sessions.findByIdAndUserId(run.getSession().getId(), user.getId())
                    .orElseThrow(AiChatContextMismatchException::new);
            useFamily(session.getFamily() == null ? null : session.getFamily().getId());
            policy.authorizeSession(user, session);
        }
        return response(run);
    }

    private AgentRunResponse response(AgentRun run) {
        AgentRunResult result = run.getResult() == null
                ? new AgentRunResult(List.of(), false, false, false, List.of()) : run.getResult();
        String reply = run.getMessageId() == null ? null
                : messages.findById(run.getMessageId()).map(AiChatMessage::getContent).orElse(null);
        return new AgentRunResponse(run.getId(), run.getSession().getId(), run.getStatus().name(), run.getStage(),
                reply, result.followUpQuestions(), result.needsDoctor(), result.needsEmergency(),
                result.incomplete(), result.draftIds(), run.getErrorCode());
    }

    /**
     * Without a family header the profile's own family applies, as when the session was opened. This
     * only fills a gap; access is still decided by the policy. The interceptor clears it afterwards.
     */
    private static void useFamily(Long familyId) {
        if (FamilyRequestContext.getFamilyId() == null && familyId != null) {
            FamilyRequestContext.set(familyId, null);
        }
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
