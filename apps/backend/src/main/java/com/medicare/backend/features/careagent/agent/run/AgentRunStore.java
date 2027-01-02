package com.medicare.backend.features.careagent.agent.run;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.aichat.entity.AiChatConsent;
import com.medicare.backend.features.aichat.entity.AiChatMessage;
import com.medicare.backend.features.aichat.entity.AiChatSession;
import com.medicare.backend.features.aichat.enums.ChatMode;
import com.medicare.backend.features.aichat.exception.AiChatContextMismatchException;
import com.medicare.backend.features.aichat.repository.AiChatConsentRepository;
import com.medicare.backend.features.aichat.repository.AiChatMessageRepository;
import com.medicare.backend.features.aichat.repository.AiChatSessionRepository;
import com.medicare.backend.features.aichat.service.AiChatAuthorization;
import com.medicare.backend.features.aichat.service.AiChatPolicyService;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.careagent.draft.ActionDraft;
import com.medicare.backend.features.careagent.draft.ActionDraftRepository;
import com.medicare.backend.features.careagent.draft.ActionDraftStatus;
import com.medicare.backend.features.careagent.draft.ActionDraftType;
import com.medicare.backend.features.careagent.dto.AgentMessageRequest;
import com.medicare.backend.features.careagent.dto.BookingSuggestion;
import com.medicare.backend.features.family.entity.Family;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Short transactions around one agent turn; none of them is open while the model or a tool works.
 * Locks are taken in the order consents, session, run, drafts, matching consent revocation.
 */
@Service
@RequiredArgsConstructor
public class AgentRunStore {

    public static final String THINKING = "THINKING";
    static final String INTERRUPTED = "INTERRUPTED";
    static final String SAVED_ELSEWHERE_REPLY = "Đơn này vừa được lưu ở nơi khác nên mình không soạn lại nữa.";

    static final String BOOKING_REPLACED = " Phiếu soạn trước đó không còn dùng nữa.";
    static final String BOOKING_SENT_REPLY = "Phiếu soạn trước đó vừa được gửi nên mình không soạn phiếu mới nữa. "
            + "Bạn xem lại phiếu đã gửi trong mục đặt khám nhé.";

    private final AgentRunRepository runs;
    private final AiChatSessionRepository sessions;
    private final AiChatMessageRepository messages;
    private final AiChatConsentRepository consents;
    private final AiChatPolicyService policy;
    private final ActionDraftRepository drafts;
    private final EntityManager entityManager;

    /** The run an earlier copy of this request started, if any. */
    @Transactional
    public Optional<AgentRun> findReplay(Long userId, String keyHash, String requestHash) {
        Optional<AgentRun> found = runs.findByKeyForUpdate(userId, keyHash);
        found.ifPresent(run -> {
            if (!run.getRequestHash().equals(requestHash)) {
                throw DuplicateResourceException.forUser("Yêu cầu này đã được dùng cho một nội dung khác.");
            }
            interruptIfStale(run);
        });
        return found;
    }

    @Transactional
    public OpenedRun open(
            User user,
            AgentMessageRequest request,
            AiChatAuthorization authorization,
            String keyHash,
            String requestHash) {
        AiChatSession session = request.conversationId() == null ? null : lockSession(user, request.conversationId());
        Optional<AgentRun> earlier = findReplay(user.getId(), keyHash, requestHash);
        if (earlier.isPresent()) {
            return new OpenedRun(earlier.get(), earlier.get().getSession(), true);
        }
        if (session == null) {
            session = sessions.saveAndFlush(newSession(user, authorization));
        } else {
            requireSameScope(user, session, request);
            for (AgentRun running : runs.findBySessionAndStatusForUpdate(session.getId(), AgentRunStatus.RUNNING)) {
                interruptIfStale(running);
                if (running.getStatus() == AgentRunStatus.RUNNING) {
                    throw DuplicateResourceException.forUser("Trợ lý đang trả lời câu trước. Vui lòng đợi một chút.");
                }
            }
            runs.flush();
        }
        if (request.prescriptionDraftId() != null) {
            session.setAgentPrescriptionDraftId(requirePrescription(user, request).getId());
        }
        AgentRun run = runs.saveAndFlush(newRun(user, session, keyHash, requestHash)
                .status(AgentRunStatus.RUNNING).stage(THINKING).build());
        return new OpenedRun(run, session, false);
    }

    /** Records progress. False means the turn was stopped and must not go on. */
    @Transactional
    public boolean advance(Long runId, String stage, List<AgentRunStep> steps, List<Long> doctorIds) {
        AgentRun run = runs.findByIdForUpdate(runId).orElse(null);
        if (run == null) {
            return false;
        }
        interruptIfStale(run);
        if (run.getStatus() != AgentRunStatus.RUNNING) {
            return false;
        }
        run.setStage(stage);
        run.setSteps(List.copyOf(steps));
        run.setDoctorIds(List.copyOf(doctorIds));
        return true;
    }

    /**
     * Saves the question and the answer together. Nothing is saved when the turn was stopped meanwhile;
     * throws when consent or access was lost, and the caller then ends the run with {@link #fail}.
     */
    @Transactional
    public void complete(User user, Long runId, String question, String reply, AgentRunResult result) {
        AgentRun observed = runs.findById(runId).orElse(null);
        if (observed == null) {
            cancelDrafts(user.getId(), result.draftIds());
            return;
        }
        Long sessionId = observed.getSession().getId();
        AiChatSession session = lockForAnswer(user, sessionId);
        AgentRun run = runs.findByIdForUpdate(runId).orElseThrow();
        entityManager.refresh(run, LockModeType.PESSIMISTIC_WRITE);
        if (run.getStatus() != AgentRunStatus.RUNNING) {
            cancelDrafts(user.getId(), result.draftIds());
            return;
        }

        String answer = reply;
        List<Long> pending = new ArrayList<>();
        for (Long draftId : result.draftIds()) {
            ActionDraft draft = drafts.findByIdForUpdate(draftId).orElse(null);
            if (draft == null || draft.getStatus() != ActionDraftStatus.PENDING) {
                continue;
            }
            if (draft.getType() == ActionDraftType.MEDICATION_BATCH && !replacePrescription(session, draft)) {
                draft.setStatus(ActionDraftStatus.CANCELLED);
                answer = SAVED_ELSEWHERE_REPLY;
                continue;
            }
            if (draft.getType() == ActionDraftType.FOLLOW_UP_BOOKING) {
                List<ActionDraft> earlier = earlierBookings(session, result.draftIds());
                if (earlier.stream().anyMatch(old -> old.getStatus() == ActionDraftStatus.CONFIRMED
                        && old.getConfirmedAt() != null && old.getConfirmedAt().isAfter(run.getStartedAt()))) {
                    draft.setStatus(ActionDraftStatus.CANCELLED);
                    answer = BOOKING_SENT_REPLY;
                    continue;
                }
                List<ActionDraft> waiting = earlier.stream()
                        .filter(old -> old.statusAt(Instant.now()) == ActionDraftStatus.PENDING).toList();
                waiting.forEach(old -> old.setStatus(ActionDraftStatus.CANCELLED));
                answer += waiting.isEmpty() ? "" : BOOKING_REPLACED;
            }
            pending.add(draftId);
        }
        saveAnswer(run, session, question, answer, new AgentRunResult(result.followUpQuestions(),
                result.needsDoctor(), result.needsEmergency(), result.incomplete(), pending));
    }

    /** Ends a turn without an answer. The question is not kept: the app still has it and may send it again. */
    @Transactional
    public void fail(Long runId, String errorCode, List<Long> draftIdsToCancel) {
        runs.findByIdForUpdate(runId).ifPresent(run -> {
            if (run.getStatus() == AgentRunStatus.RUNNING) {
                run.finish(AgentRunStatus.FAILED, errorCode);
            }
            cancelDrafts(run.getUserId(), draftIdsToCancel);
        });
    }

    @Transactional
    public AgentRun cancel(Long runId, Long userId) {
        AgentRun run = owned(runs.findByIdForUpdate(runId), runId, userId);
        interruptIfStale(run);
        if (run.getStatus() == AgentRunStatus.RUNNING) {
            run.finish(AgentRunStatus.CANCELLED, null);
        }
        return run;
    }

    @Transactional
    public AgentRun get(Long runId, Long userId) {
        AgentRun run = owned(runs.findById(runId), runId, userId);
        if (run.isStale(Instant.now())) {
            run = runs.findByIdForUpdate(runId).orElseThrow(() -> notFound(runId));
            entityManager.refresh(run, LockModeType.PESSIMISTIC_WRITE);
            interruptIfStale(run);
        }
        return run;
    }

    /**
     * Stores an emergency reply at once, stopping whatever else the session was doing.
     * A session that no longer fits is left alone and a new one is used, so the reply is never refused.
     */
    @Transactional
    public AgentRun answerEmergency(
            User user,
            AgentMessageRequest request,
            AiChatAuthorization authorization,
            String keyHash,
            String requestHash,
            String question,
            String reply,
            AgentRunResult result) {
        AiChatSession session = null;
        if (request.conversationId() != null) {
            session = sessions.findByIdAndUserIdForUpdate(request.conversationId(), user.getId())
                    .filter(found -> fits(user, found, request)).orElse(null);
        }
        if (session == null) {
            session = sessions.saveAndFlush(newSession(user, authorization));
        }
        runs.findBySessionAndStatusForUpdate(session.getId(), AgentRunStatus.RUNNING)
                .forEach(running -> running.finish(AgentRunStatus.CANCELLED, null));
        runs.flush();
        // The app attaches a scan to the first question only, so it is kept for the next one.
        findPrescription(user, request).map(ActionDraft::getId).ifPresent(session::setAgentPrescriptionDraftId);
        AgentRun run = runs.saveAndFlush(newRun(user, session, keyHash, requestHash)
                .status(AgentRunStatus.RUNNING).build());
        saveAnswer(run, session, question, reply, result);
        return run;
    }

    /** Which kinds of draft from this session the user really confirmed. */
    @Transactional(readOnly = true)
    public Set<ActionDraftType> confirmedDraftTypes(Long sessionId) {
        Set<Long> ids = preparedDraftIds(sessionId);
        sessions.findById(sessionId).map(AiChatSession::getAgentPrescriptionDraftId).ifPresent(ids::add);
        Set<ActionDraftType> types = EnumSet.noneOf(ActionDraftType.class);
        drafts.findAllById(ids).stream().filter(draft -> draft.getStatus() == ActionDraftStatus.CONFIRMED)
                .forEach(draft -> types.add(draft.getType()));
        return types;
    }

    /** The prepared visit of this conversation that the user has not sent yet. */
    @Transactional(readOnly = true)
    public Optional<BookingSuggestion> waitingBooking(Long sessionId) {
        Instant now = Instant.now();
        return drafts.findAllById(preparedDraftIds(sessionId)).stream()
                .filter(draft -> draft.getType() == ActionDraftType.FOLLOW_UP_BOOKING
                        && draft.statusAt(now) == ActionDraftStatus.PENDING)
                .max(Comparator.comparing(ActionDraft::getId))
                .map(draft -> draft.getPayload().followUp().suggestion());
    }

    private Set<Long> preparedDraftIds(Long sessionId) {
        Set<Long> ids = new HashSet<>();
        runs.findBySessionId(sessionId).stream().map(AgentRun::getResult).filter(Objects::nonNull)
                .forEach(result -> ids.addAll(result.draftIds()));
        return ids;
    }

    private AiChatSession lockSession(User user, Long sessionId) {
        return sessions.findByIdAndUserIdForUpdate(sessionId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("AiChatSession", sessionId));
    }

    private AiChatSession lockForAnswer(User user, Long sessionId) {
        AiChatSession observed = sessions.findByIdAndUserId(sessionId, user.getId())
                .orElseThrow(AiChatContextMismatchException::new);
        Long epoch = observed.getContextEpoch();
        for (AiChatConsent consent : List.of(observed.getMessageConsent(), observed.getProfileConsent())) {
            AiChatConsent locked = consents.findByIdForUpdate(consent.getId())
                    .orElseThrow(AiChatContextMismatchException::new);
            entityManager.refresh(locked, LockModeType.PESSIMISTIC_WRITE);
        }
        AiChatSession session = lockSession(user, sessionId);
        entityManager.refresh(session, LockModeType.PESSIMISTIC_WRITE);
        if (!Objects.equals(epoch, session.getContextEpoch())) {
            throw new AiChatContextMismatchException();
        }
        policy.authorizeSession(user, session);
        return session;
    }

    private void requireSameScope(User user, AiChatSession session, AgentMessageRequest request) {
        policy.authorizeSession(user, session);
        if (!ChatMode.AGENT.name().equals(session.getMode())
                || !session.getSubjectProfile().getId().equals(request.profileId())) {
            throw new AiChatContextMismatchException();
        }
    }

    private boolean fits(User user, AiChatSession session, AgentMessageRequest request) {
        try {
            requireSameScope(user, session, request);
            return true;
        } catch (AiChatContextMismatchException otherContext) {
            return false;
        }
    }

    private ActionDraft requirePrescription(User user, AgentMessageRequest request) {
        return findPrescription(user, request).orElseThrow(() -> new BadRequestException(
                "Đơn thuốc này không còn chờ xác nhận. Vui lòng quét lại đơn."));
    }

    private Optional<ActionDraft> findPrescription(User user, AgentMessageRequest request) {
        return Optional.ofNullable(request.prescriptionDraftId()).flatMap(drafts::findById)
                .filter(draft -> draft.getCreatorUserId().equals(user.getId())
                        && draft.getHealthProfileId().equals(request.profileId())
                        && draft.getType() == ActionDraftType.MEDICATION_BATCH
                        && draft.statusAt(Instant.now()) == ActionDraftStatus.PENDING);
    }

    /** False when the prescription was confirmed meanwhile, so the new draft would save it twice. */
    private boolean replacePrescription(AiChatSession session, ActionDraft replacement) {
        Long oldId = session.getAgentPrescriptionDraftId();
        ActionDraft old = oldId == null || oldId.equals(replacement.getId())
                ? null : drafts.findByIdForUpdate(oldId).orElse(null);
        if (old != null) {
            entityManager.refresh(old, LockModeType.PESSIMISTIC_WRITE);
            if (old.getStatus() == ActionDraftStatus.CONFIRMED) {
                return false;
            }
            if (old.getStatus() == ActionDraftStatus.PENDING) {
                old.setStatus(ActionDraftStatus.CANCELLED);
            }
        }
        session.setAgentPrescriptionDraftId(replacement.getId());
        return true;
    }

    /** Bookings prepared by earlier turns of this conversation, locked so that none is confirmed meanwhile. */
    private List<ActionDraft> earlierBookings(AiChatSession session, List<Long> current) {
        List<ActionDraft> earlier = new ArrayList<>();
        runs.findBySessionId(session.getId()).stream().map(AgentRun::getResult).filter(Objects::nonNull)
                .flatMap(result -> result.draftIds().stream()).distinct().sorted()
                .filter(id -> !current.contains(id))
                .forEach(id -> drafts.findByIdForUpdate(id)
                        .filter(draft -> draft.getType() == ActionDraftType.FOLLOW_UP_BOOKING)
                        .ifPresent(draft -> {
                            entityManager.refresh(draft, LockModeType.PESSIMISTIC_WRITE);
                            earlier.add(draft);
                        }));
        return earlier;
    }

    private void cancelDrafts(Long userId, List<Long> draftIds) {
        for (Long draftId : draftIds) {
            drafts.findByIdForUpdate(draftId)
                    .filter(draft -> draft.getCreatorUserId().equals(userId)
                            && draft.getStatus() == ActionDraftStatus.PENDING)
                    .ifPresent(draft -> draft.setStatus(ActionDraftStatus.CANCELLED));
        }
    }

    private void saveAnswer(
            AgentRun run, AiChatSession session, String question, String reply, AgentRunResult result) {
        messages.saveAndFlush(AiChatMessage.builder().session(session).role("USER").content(question).build());
        AiChatMessage answer = messages.saveAndFlush(
                AiChatMessage.builder().session(session).role("ASSISTANT").content(reply).build());
        run.setMessageId(answer.getId());
        run.setResult(result);
        run.finish(AgentRunStatus.COMPLETED, null);
    }

    private AgentRun.AgentRunBuilder newRun(User user, AiChatSession session, String keyHash, String requestHash) {
        List<Long> doctorIds = runs.findFirstBySessionIdOrderByIdDesc(session.getId())
                .map(AgentRun::getDoctorIds).orElse(List.of());
        return AgentRun.builder()
                .session(session)
                .userId(user.getId())
                .requestKeyHash(keyHash)
                .requestHash(requestHash)
                .doctorIds(List.copyOf(doctorIds))
                .startedAt(Instant.now());
    }

    private static AiChatSession newSession(User user, AiChatAuthorization authorization) {
        Family family = null;
        if (authorization.familyId() != null) {
            family = new Family();
            family.setId(authorization.familyId());
        }
        return AiChatSession.builder()
                .user(user)
                .status("ACTIVE")
                .mode(authorization.mode().name())
                .subjectProfile(authorization.profile())
                .family(family)
                .messageConsent(authorization.messageConsent())
                .profileConsent(authorization.profileConsent())
                .contextEpoch(0L)
                .noticeVersion(authorization.messageConsent().getNoticeVersion())
                .build();
    }

    private static void interruptIfStale(AgentRun run) {
        if (run.isStale(Instant.now())) {
            run.finish(AgentRunStatus.FAILED, INTERRUPTED);
        }
    }

    private static AgentRun owned(Optional<AgentRun> run, Long runId, Long userId) {
        return run.filter(found -> found.getUserId().equals(userId)).orElseThrow(() -> notFound(runId));
    }

    private static ResourceNotFoundException notFound(Long runId) {
        return new ResourceNotFoundException("AgentRun", "id", String.valueOf(runId));
    }
}
