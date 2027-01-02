package com.medicare.backend.features.careagent.agent.run;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.DuplicateResourceException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.aichat.entity.AiChatMessage;
import com.medicare.backend.features.aichat.exception.AiChatContextMismatchException;
import com.medicare.backend.features.aichat.repository.AiChatMessageRepository;
import com.medicare.backend.features.aichat.repository.AiChatSessionRepository;
import com.medicare.backend.features.careagent.agent.AgentIntegrationTestBase;
import com.medicare.backend.features.careagent.draft.ActionDraft;
import com.medicare.backend.features.careagent.draft.ActionDraftConfirmService;
import com.medicare.backend.features.careagent.draft.ActionDraftRepository;
import com.medicare.backend.features.careagent.draft.ActionDraftStatus;
import com.medicare.backend.features.careagent.draft.ActionDraftType;
import com.medicare.backend.features.booking.enums.BookingRequestType;
import com.medicare.backend.features.careagent.dto.AgentMessageRequest;
import com.medicare.backend.features.careagent.dto.BookingSuggestion;
import com.medicare.backend.features.careagent.dto.ConfirmActionDraftRequest;
import com.medicare.backend.features.careagent.dto.CreateActionDraftRequest;
import com.medicare.backend.features.careagent.dto.FollowUpDraft;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class AgentRunStoreIntegrationTest extends AgentIntegrationTestBase {

    @Autowired
    private AgentRunStore store;
    @Autowired
    private AgentRunRepository runs;
    @Autowired
    private AiChatMessageRepository messages;
    @Autowired
    private AiChatSessionRepository sessions;
    @Autowired
    private ActionDraftConfirmService confirmations;
    @Autowired
    private ActionDraftRepository draftRows;

    private Long agentConsentId;

    @BeforeEach
    void consent() {
        agentConsentId = consentToAgent(ALL_CATEGORIES);
    }

    @Test
    void answerIsStoredAsTwoMessagesAndReadBack() {
        OpenedRun opened = open("k", null, null);
        assertThat(store.advance(opened.run().getId(), "get_dose_history",
                List.of(new AgentRunStep("get_dose_history", "OK", 12)), List.of(5L))).isTrue();
        assertThat(store.get(opened.run().getId(), owner.getId()).getStage()).isEqualTo("get_dose_history");

        complete(opened, List.of());

        AgentRun run = store.get(opened.run().getId(), owner.getId());
        assertThat(run.getStatus()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(run.getSteps()).containsExactly(new AgentRunStep("get_dose_history", "OK", 12));
        assertThat(run.getResult().followUpQuestions()).containsExactly("Hỏi tiếp?");
        assertThat(texts(opened)).containsExactly("Câu hỏi", "Trả lời");
        assertThat(messages.findById(run.getMessageId()).orElseThrow().getContent()).isEqualTo("Trả lời");
    }

    @Test
    void sameKeyReturnsTheSameRun() {
        OpenedRun first = open("k", null, null);
        OpenedRun again = open("k", null, null);

        assertThat(again.replayed()).isTrue();
        assertThat(again.run().getId()).isEqualTo(first.run().getId());
        assertThat(store.findReplay(owner.getId(), key("k"), "hash")).isPresent();
    }

    @Test
    void sameKeyWithOtherTextIsRejected() {
        open("k", null, null);

        assertThatThrownBy(() -> store.findReplay(owner.getId(), key("k"), "other"))
                .isInstanceOf(DuplicateResourceException.class);
        assertThatThrownBy(() -> store.open(owner, request(null, null), authorize(), key("k"), "other"))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void secondRunInTheSameSessionWaitsForTheFirst() {
        OpenedRun first = open("k1", null, null);
        Long session = first.session().getId();

        assertThatThrownBy(() -> open("k2", session, null)).isInstanceOf(DuplicateResourceException.class);

        store.advance(first.run().getId(), "THINKING", List.of(), List.of(8L, 9L));
        complete(first, List.of());
        OpenedRun second = open("k2", session, null);
        assertThat(second.replayed()).isFalse();
        // "doctor_1" still means the same doctor in the next turn.
        assertThat(second.run().getDoctorIds()).containsExactly(8L, 9L);
    }

    @Test
    void staleRunBecomesInterruptedAndAllowsRetry() {
        OpenedRun first = open("k1", null, null);
        age(first);

        AgentRun read = store.get(first.run().getId(), owner.getId());

        assertThat(read.getStatus()).isEqualTo(AgentRunStatus.FAILED);
        assertThat(read.getErrorCode()).isEqualTo("INTERRUPTED");
        assertThat(store.advance(first.run().getId(), "THINKING", List.of(), List.of())).isFalse();

        OpenedRun second = open("k2", first.session().getId(), null);
        age(second);
        assertThat(open("k3", first.session().getId(), null).replayed()).isFalse();
    }

    @Test
    void cancelledRunStoresNoAnswerAndNoDraft() {
        OpenedRun opened = open("k", null, null);
        Long prepared = prescription("Hapacol 500");

        assertThat(store.cancel(opened.run().getId(), owner.getId()).getStatus()).isEqualTo(AgentRunStatus.CANCELLED);
        complete(opened, List.of(prepared));

        assertThat(texts(opened)).isEmpty();
        assertThat(drafts.get(prepared).status()).isEqualTo(ActionDraftStatus.CANCELLED);
        assertThat(store.get(opened.run().getId(), owner.getId()).getStatus()).isEqualTo(AgentRunStatus.CANCELLED);
    }

    @Test
    void cancellingAFinishedRunChangesNothing() {
        OpenedRun opened = open("k", null, null);
        complete(opened, List.of());

        assertThat(store.cancel(opened.run().getId(), owner.getId()).getStatus()).isEqualTo(AgentRunStatus.COMPLETED);
    }

    @Test
    void revokedConsentStoresNoAnswerAndNoDraft() {
        OpenedRun opened = open("k", null, null);
        Long prepared = prescription("Hapacol 500");
        consentService.revoke(agentConsentId);

        assertThatThrownBy(() -> complete(opened, List.of(prepared)))
                .isInstanceOf(AiChatContextMismatchException.class);
        store.fail(opened.run().getId(), "CONSENT_REVOKED", List.of(prepared));

        assertThat(texts(opened)).isEmpty();
        assertThat(drafts.get(prepared).status()).isEqualTo(ActionDraftStatus.CANCELLED);
        assertThat(store.get(opened.run().getId(), owner.getId()).getErrorCode()).isEqualTo("CONSENT_REVOKED");
    }

    @Test
    void failedRunKeepsTheOldPrescriptionDraft() {
        Long scanned = prescription("Hapacol 500");
        OpenedRun opened = open("k", null, scanned);
        Long prepared = prescription("Hapacol 500");

        store.fail(opened.run().getId(), "TIMEOUT", List.of(prepared));

        assertThat(drafts.get(scanned).status()).isEqualTo(ActionDraftStatus.PENDING);
        assertThat(drafts.get(prepared).status()).isEqualTo(ActionDraftStatus.CANCELLED);
        assertThat(session(opened).getAgentPrescriptionDraftId()).isEqualTo(scanned);
    }

    @Test
    void completedRunLeavesOnePendingPrescriptionDraft() {
        Long scanned = prescription("Hapacol 500");
        OpenedRun opened = open("k", null, scanned);
        Long prepared = prescription("Hapacol 500");

        complete(opened, List.of(prepared));

        assertThat(drafts.get(scanned).status()).isEqualTo(ActionDraftStatus.CANCELLED);
        assertThat(drafts.get(prepared).status()).isEqualTo(ActionDraftStatus.PENDING);
        assertThat(session(opened).getAgentPrescriptionDraftId()).isEqualTo(prepared);
        assertThat(store.get(opened.run().getId(), owner.getId()).getResult().draftIds()).containsExactly(prepared);
    }

    @Test
    void prescriptionSavedElsewhereDiscardsTheNewDraft() {
        Long scanned = prescription("Hapacol 500");
        OpenedRun opened = open("k", null, scanned);
        Long prepared = prescription("Hapacol 500");
        confirm(scanned);

        complete(opened, List.of(prepared));

        assertThat(drafts.get(prepared).status()).isEqualTo(ActionDraftStatus.CANCELLED);
        assertThat(texts(opened).get(1)).contains("vừa được lưu ở nơi khác");
        assertThat(store.get(opened.run().getId(), owner.getId()).getResult().draftIds()).isEmpty();
        assertThat(store.confirmedDraftTypes(opened.session().getId()))
                .containsExactly(ActionDraftType.MEDICATION_BATCH);
    }

    @Test
    void aNewBookingDraftReplacesTheOneFromAnEarlierTurn() {
        OpenedRun first = open("k1", null, null);
        Long morning = booking();
        complete(first, List.of(morning));
        assertThat(texts(first).get(1)).isEqualTo("Trả lời");

        OpenedRun second = open("k2", first.session().getId(), null);
        Long afternoon = booking();
        complete(second, List.of(afternoon));

        assertThat(drafts.get(morning).status()).isEqualTo(ActionDraftStatus.CANCELLED);
        assertThat(drafts.get(afternoon).status()).isEqualTo(ActionDraftStatus.PENDING);
        assertThat(texts(second).get(3)).startsWith("Trả lời").contains("Phiếu soạn trước đó");
    }

    @Test
    void anAnswerWithoutABookingKeepsTheWaitingOne() {
        OpenedRun first = open("k1", null, null);
        Long waiting = booking();
        complete(first, List.of(waiting));

        complete(open("k2", first.session().getId(), null), List.of(prescription("Hapacol 500")));

        assertThat(drafts.get(waiting).status()).isEqualTo(ActionDraftStatus.PENDING);
    }

    @Test
    void aBookingFromAnotherConversationIsLeftAlone() {
        OpenedRun other = open("k1", null, null);
        Long waiting = booking();
        complete(other, List.of(waiting));

        complete(open("k2", null, null), List.of(booking()));

        assertThat(drafts.get(waiting).status()).isEqualTo(ActionDraftStatus.PENDING);
    }

    @Test
    void aBookingSentWhileItsReplacementWasPreparedDiscardsTheReplacement() {
        OpenedRun first = open("k1", null, null);
        Long sent = booking();
        complete(first, List.of(sent));
        OpenedRun second = open("k2", first.session().getId(), null);
        Long prepared = booking();
        markSent(sent, Instant.now());

        complete(second, List.of(prepared));

        assertThat(drafts.get(sent).status()).isEqualTo(ActionDraftStatus.CONFIRMED);
        assertThat(drafts.get(prepared).status()).isEqualTo(ActionDraftStatus.CANCELLED);
        assertThat(texts(second).get(3)).contains("vừa được gửi");
        assertThat(store.get(second.run().getId(), owner.getId()).getResult().draftIds()).isEmpty();
    }

    @Test
    void aBookingSentInAnEarlierTurnDoesNotBlockANewOne() {
        OpenedRun first = open("k1", null, null);
        Long sent = booking();
        complete(first, List.of(sent));
        markSent(sent, Instant.now().minusSeconds(30));
        Long next = booking();

        OpenedRun second = open("k2", first.session().getId(), null);
        complete(second, List.of(next));

        assertThat(drafts.get(next).status()).isEqualTo(ActionDraftStatus.PENDING);
        assertThat(texts(second).get(3)).isEqualTo("Trả lời");
    }

    @Test
    void theNewestWaitingBookingOfTheConversationIsFound() {
        BookingSuggestion morning = suggestion(4, "MORNING");
        BookingSuggestion afternoon = suggestion(5, "AFTERNOON");
        OpenedRun first = open("k1", null, null);
        Long sessionId = first.session().getId();
        assertThat(store.waitingBooking(sessionId)).isEmpty();

        complete(first, List.of(booking(morning)));
        assertThat(store.waitingBooking(sessionId)).contains(morning);

        Long second = booking(afternoon);
        complete(open("k2", sessionId, null), List.of(second));
        assertThat(store.waitingBooking(sessionId)).contains(afternoon);

        markSent(second, Instant.now());
        assertThat(store.waitingBooking(sessionId)).isEmpty();
    }

    @Test
    void anExpiredBookingOrOneOfAnotherConversationIsNotWaiting() {
        OpenedRun first = open("k1", null, null);
        Long draftId = booking(suggestion(4, "MORNING"));
        complete(first, List.of(draftId));
        assertThat(store.waitingBooking(open("k2", null, null).session().getId())).isEmpty();

        ActionDraft draft = draftRows.findById(draftId).orElseThrow();
        draft.setExpiresAt(Instant.now().minusSeconds(1));
        draftRows.saveAndFlush(draft);
        assertThat(store.waitingBooking(first.session().getId())).isEmpty();
    }

    @Test
    void onlyOnesOwnWaitingPrescriptionCanBeAttached() {
        Long cancelled = prescription("Hapacol 500");
        drafts.cancel(cancelled);
        assertThatThrownBy(() -> open("k1", null, cancelled)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> open("k2", null, 999_999L)).isInstanceOf(BadRequestException.class);
        assertThat(store.confirmedDraftTypes(open("k3", null, null).session().getId())).isEmpty();
    }

    @Test
    void anotherUsersRunIsNotFound() {
        OpenedRun opened = open("k", null, null);
        Long stranger = newUser().getId();

        assertThatThrownBy(() -> store.get(opened.run().getId(), stranger))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> store.cancel(opened.run().getId(), stranger))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void emergencyStopsTheRunningTurnAndSurvivesAnUnusableSession() {
        OpenedRun running = open("k1", null, null);
        AgentRunResult emergency = new AgentRunResult(List.of(), true, true, false, List.of());

        AgentRun answered = store.answerEmergency(owner, request(running.session().getId(), null), authorize(),
                key("k2"), "hash", "Khó thở", "Gọi 115", emergency);

        assertThat(answered.getStatus()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(store.get(running.run().getId(), owner.getId()).getStatus()).isEqualTo(AgentRunStatus.CANCELLED);
        assertThat(texts(running)).containsExactly("Khó thở", "Gọi 115");

        // A new consent makes the old session unusable; the warning must still get through.
        consentService.revoke(agentConsentId);
        consentToAgent(ALL_CATEGORIES);
        AgentRun later = store.answerEmergency(owner, request(running.session().getId(), null), authorize(),
                key("k3"), "hash", "Khó thở", "Gọi 115", emergency);
        assertThat(later.getStatus()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(later.getSession().getId()).isNotEqualTo(running.session().getId());
    }

    @Test
    void emergencyKeepsTheAttachedPrescriptionForTheNextQuestion() {
        AgentRunResult emergency = new AgentRunResult(List.of(), true, true, false, List.of());
        Long scanned = prescription("Hapacol 500");

        AgentRun answered = store.answerEmergency(owner, request(null, scanned), authorize(),
                key("k1"), "hash", "Khó thở", "Gọi 115", emergency);
        assertThat(sessions.findById(answered.getSession().getId()).orElseThrow().getAgentPrescriptionDraftId())
                .isEqualTo(scanned);

        // A prescription that no longer waits must not hold the warning back.
        drafts.cancel(scanned);
        AgentRun later = store.answerEmergency(owner, request(null, scanned), authorize(),
                key("k2"), "hash", "Khó thở", "Gọi 115", emergency);
        assertThat(later.getStatus()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(sessions.findById(later.getSession().getId()).orElseThrow().getAgentPrescriptionDraftId()).isNull();
    }

    @Test
    void deletingTheSessionDeletesItsRuns() {
        OpenedRun opened = open("k", null, null);

        sessions.deleteById(opened.session().getId());

        assertThat(runs.findById(opened.run().getId())).isEmpty();
    }

    private OpenedRun open(String key, Long conversationId, Long prescriptionDraftId) {
        return store.open(owner, request(conversationId, prescriptionDraftId), authorize(), key(key), "hash");
    }

    private AgentMessageRequest request(Long conversationId, Long prescriptionDraftId) {
        return new AgentMessageRequest("Câu hỏi", profile.getId(), conversationId, prescriptionDraftId);
    }

    private void complete(OpenedRun opened, List<Long> draftIds) {
        store.complete(owner, opened.run().getId(), "Câu hỏi", "Trả lời",
                new AgentRunResult(List.of("Hỏi tiếp?"), false, false, false, draftIds));
    }

    private Long booking() {
        return booking(null);
    }

    private Long booking(BookingSuggestion suggestion) {
        return drafts.create(profile.getId(), null, new CreateActionDraftRequest(
                ActionDraftType.FOLLOW_UP_BOOKING, null, null, new FollowUpDraft(null, null, suggestion))).id();
    }

    private static BookingSuggestion suggestion(int day, String shift) {
        return new BookingSuggestion(9L, BookingRequestType.OFFLINE_CLINIC, LocalDate.of(2027, 1, day), shift);
    }

    private void markSent(Long draftId, Instant when) {
        ActionDraft draft = draftRows.findById(draftId).orElseThrow();
        draft.setStatus(ActionDraftStatus.CONFIRMED);
        draft.setConfirmedAt(when);
        draftRows.saveAndFlush(draft);
    }

    private void confirm(Long draftId) {
        confirmations.confirm(draftId,
                new ConfirmActionDraftRequest(drafts.get(draftId).check().checkHash(), List.of(), null));
    }

    private void age(OpenedRun opened) {
        AgentRun run = runs.findById(opened.run().getId()).orElseThrow();
        run.setStartedAt(Instant.now().minusSeconds(61));
        runs.saveAndFlush(run);
    }

    private List<String> texts(OpenedRun opened) {
        return messages.findBySessionIdOrderByCreatedAtAsc(opened.session().getId()).stream()
                .map(AiChatMessage::getContent).toList();
    }

    private com.medicare.backend.features.aichat.entity.AiChatSession session(OpenedRun opened) {
        return sessions.findById(opened.session().getId()).orElseThrow();
    }

    private String key(String name) {
        return owner.getId() + "-" + name + "-" + UUID.nameUUIDFromBytes(name.getBytes());
    }
}
