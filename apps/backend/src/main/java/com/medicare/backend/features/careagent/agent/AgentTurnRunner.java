package com.medicare.backend.features.careagent.agent;

import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.features.ai.AiGatewayClient;
import com.medicare.backend.features.aichat.dto.request.ChatV2HistoryTurn;
import com.medicare.backend.features.aichat.entity.AiChatSession;
import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.aichat.exception.AiChatContextMismatchException;
import com.medicare.backend.features.aichat.repository.AiChatSessionRepository;
import com.medicare.backend.features.aichat.service.AiChatAuthorization;
import com.medicare.backend.features.aichat.service.AiChatEmergencyGuard;
import com.medicare.backend.features.aichat.service.AiChatPolicyService;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.careagent.agent.gateway.AgentStepRequest;
import com.medicare.backend.features.careagent.agent.gateway.AgentStepResponse;
import com.medicare.backend.features.careagent.agent.gateway.AgentToolExchange;
import com.medicare.backend.features.careagent.agent.run.AgentRunResult;
import com.medicare.backend.features.careagent.agent.run.AgentRunStep;
import com.medicare.backend.features.careagent.agent.run.AgentRunStore;
import com.medicare.backend.features.careagent.agent.tool.AgentDates;
import com.medicare.backend.features.careagent.agent.tool.AgentText;
import com.medicare.backend.features.careagent.agent.tool.AgentToolContext;
import com.medicare.backend.features.careagent.agent.tool.AgentToolResult;
import com.medicare.backend.features.careagent.agent.tool.AgentToolResult.MedicineDose;
import com.medicare.backend.features.careagent.agent.tool.AgentToolbox;
import com.medicare.backend.features.careagent.agent.tool.DoctorRefs;
import com.medicare.backend.features.careagent.dto.BookingSuggestion;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/** Lets the model ask for one tool at a time until it answers, within fixed limits. */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentTurnRunner {

    static final int MAX_TOOL_CALLS = 4;
    static final Duration TURN_LIMIT = Duration.ofSeconds(25);
    private static final int MAX_BAD_ARGUMENTS = 2;
    private static final Duration SHORTEST_MODEL_CALL = Duration.ofSeconds(2);
    /** The AI service gives up slightly earlier, so its own error arrives before ours. */
    private static final Duration NETWORK_MARGIN = Duration.ofMillis(500);
    private static final int MAX_FOLLOW_UPS = 3;
    private static final int MAX_MESSAGE = 4000;
    private static final String UNFINISHED = "Mình chưa làm xong phần còn lại.";

    private final AiChatPolicyService policy;
    private final AiChatSessionRepository sessions;
    private final AgentRunStore store;
    private final AgentToolbox toolbox;
    private final AiGatewayClient gateway;
    private final AgentReplyGuard guard;
    private final AgentHistory history;

    private static final String BOOKING = AgentToolName.PREPARE_BOOKING_DRAFT.wireName();
    private static final String MEDICATION = AgentToolName.PREPARE_MEDICATION_DRAFT.wireName();
    private static final String CONFIRM = "bam xac nhan";

    Clock clock = Clock.systemUTC();

    /** Never throws: the run always ends as completed, failed or stopped. */
    public void run(User user, Long runId, AiChatSession session, String question) {
        Turn turn = new Turn(user, runId, session.getId(), question);
        String failure;
        try {
            failure = turn.play();
        } catch (AiChatContextMismatchException revoked) {
            failure = "CONSENT_REVOKED";
        } catch (AccessDeniedException | ResourceNotFoundException lost) {
            failure = "ACCESS_LOST";
        } catch (RuntimeException unexpected) {
            StackTraceElement origin = unexpected.getStackTrace().length > 0 ? unexpected.getStackTrace()[0] : null;
            // Type and place only: the message may carry health data.
            log.error("Care agent run failed runId={} type={} at={}", runId, unexpected.getClass().getName(), origin);
            failure = "INTERNAL";
        }
        if (failure != null) {
            try {
                store.fail(runId, failure, List.copyOf(turn.createdDraftIds));
            } catch (RuntimeException storeFailure) {
                // The run is reported as interrupted once it is stale.
                log.error("Care agent run could not be closed runId={} type={}",
                        runId, storeFailure.getClass().getName());
            }
        }
    }

    private final class Turn {

        private final User user;
        private final Long runId;
        private final Long sessionId;
        private final String question;
        private final Instant deadline = clock.instant().plus(TURN_LIMIT);
        private final List<Long> createdDraftIds = new ArrayList<>();
        private final List<AgentToolExchange> exchanges = new ArrayList<>();
        private final List<AgentRunStep> steps = new ArrayList<>();
        private final Map<String, String> summaries = new LinkedHashMap<>();
        private final List<MedicineDose> doses = new ArrayList<>();
        private DoctorRefs doctors;
        private BookingSuggestion waiting;
        private LocalDate today = AgentDates.today();
        private int badArguments;
        private boolean weekdayChecked;

        private Turn(User user, Long runId, Long sessionId, String question) {
            this.user = user;
            this.runId = runId;
            this.sessionId = sessionId;
            this.question = question;
        }

        /** Returns the error code to end the run with, or null when the answer was stored. */
        private String play() {
            doctors = new DoctorRefs(store.get(runId, user.getId()).getDoctorIds());
            waiting = store.waitingBooking(sessionId).orElse(null);
            if (waiting != null) {
                // Known before the history is read, so the doctor's name is hidden there as well.
                doctors.refFor(waiting.doctorId());
            }
            List<ChatV2HistoryTurn> earlier = history.turns(sessionId, doctors);
            String message = history.hideDoctors(question, doctors);
            // Hiding a phone number or a name can make the text longer than the AI service accepts.
            message = message.substring(0, Math.min(message.length(), MAX_MESSAGE));
            while (true) {
                AgentToolContext context = stillAllowed();
                if (!store.advance(runId, AgentRunStore.THINKING, steps, doctors.ids())) {
                    return "STOPPED";
                }
                if (onlyBooked()) {
                    // Said by the server: the doctor and the time are those of the draft itself.
                    save(summaries.get(BOOKING), List.of(), false, false, false);
                    return null;
                }
                if (remaining().compareTo(SHORTEST_MODEL_CALL) < 0) {
                    return finishEarly("TIMEOUT");
                }
                boolean mustAnswer = exchanges.size() >= MAX_TOOL_CALLS || badArguments >= MAX_BAD_ARGUMENTS;
                AgentStepResponse step = ask(context, message, earlier, mustAnswer);
                if (step == null || step.wantsTool() && mustAnswer) {
                    return finishEarly(remaining().compareTo(SHORTEST_MODEL_CALL) < 0 ? "TIMEOUT" : "AI_UNAVAILABLE");
                }
                if (!step.wantsTool()) {
                    return answer(step);
                }
                if (!use(step)) {
                    return "STOPPED";
                }
            }
        }

        /** A booking was prepared and nothing but doctors was looked up for it. */
        private boolean onlyBooked() {
            return summaries.containsKey(BOOKING) && steps.stream().map(AgentRunStep::tool)
                    .allMatch(tool -> tool.equals(BOOKING) || tool.equals(AgentToolName.FIND_DOCTOR_SLOTS.wireName()));
        }

        /** Consent, membership and access can end at any moment, so they are read again before every step. */
        private AgentToolContext stillAllowed() {
            AiChatSession current = sessions.findByIdAndUserId(sessionId, user.getId())
                    .orElseThrow(AiChatContextMismatchException::new);
            AiChatAuthorization authorization = policy.authorizeSession(user, current);
            return new AgentToolContext(user.getId(), authorization.profile().getId(), authorization.familyId(),
                    authorization.profileConsent().getDataCategories(), current.getAgentPrescriptionDraftId(),
                    doctors, createdDraftIds);
        }

        private AgentStepResponse ask(
                AgentToolContext context, String message, List<ChatV2HistoryTurn> earlier, boolean mustAnswer) {
            today = AgentDates.today();
            Duration timeout = remaining();
            AgentStepRequest request = new AgentStepRequest(AgentStepRequest.SCHEMA_VERSION, message,
                    today.toString(), AgentDates.weekday(today),
                    toolbox.availableFor(context).stream().map(AgentToolName::wireName)
                            // One draft of a kind answers the question; a repeated one only takes time.
                            .filter(name -> !summaries.containsKey(name)).toList(),
                    context.prescriptionDraftId() != null, pendingBooking(context), mustAnswer,
                    timeout.minus(NETWORK_MARGIN).toMillis(), earlier, List.copyOf(exchanges));
            try {
                return gateway.agentStep(request, timeout);
            } catch (RuntimeException unavailable) {
                log.warn("Care agent model call failed runId={} type={}", runId, unavailable.getClass().getName());
                return null;
            }
        }

        /** Without this the model only reads that something was prepared, not what, and cannot change it. */
        private AgentStepRequest.PendingBooking pendingBooking(AgentToolContext context) {
            if (waiting == null || summaries.containsKey(BOOKING)
                    || !context.categories().contains(AiChatDataCategory.DOCTOR_AVAILABILITY)) {
                return null;
            }
            LocalDate date = waiting.date();
            return new AgentStepRequest.PendingBooking(doctors.refFor(waiting.doctorId()),
                    waiting.requestType().name(), date == null ? null : date.toString(),
                    date == null ? null : AgentDates.weekday(date), waiting.shift());
        }

        /** Codes become words, and "today" is the day the model was given. */
        private String wording(String text) {
            String plain = AgentWording.plain(text);
            return plain == null ? null : AgentWording.withToday(plain, today);
        }

        private boolean use(AgentStepResponse step) {
            // A name the model made up is neither shown, logged nor stored.
            String stage = AgentToolName.fromWire(step.tool()).map(AgentToolName::wireName).orElse(null);
            AgentToolContext context = stillAllowed();
            if (!store.advance(runId, stage == null ? AgentRunStore.THINKING : stage, steps, doctors.ids())) {
                return false;
            }
            Instant started = clock.instant();
            String otherDay = BOOKING.equals(stage) ? otherDayThanAsked(step.arguments()) : null;
            AgentToolResult result = otherDay != null
                    ? AgentToolResult.error(AgentToolResult.NOT_AVAILABLE, otherDay)
                    : toolbox.run(context, step.tool(), step.arguments());
            exchanges.add(new AgentToolExchange(stage == null ? "unknown" : stage,
                    step.arguments() == null ? Map.of() : step.arguments(), result.ok(), result.data()));
            steps.add(new AgentRunStep(stage == null ? "unknown" : stage, result.ok() ? "OK" : "ERROR",
                    Duration.between(started, clock.instant()).toMillis()));
            if (result.invalidArguments()) {
                badArguments++;
            }
            if (result.ok()) {
                // A second draft replaces the first one, and so does its summary.
                summaries.put(stage != null && stage.startsWith("prepare_") ? stage : "call-" + steps.size(),
                        result.plainSummary());
                doses.addAll(result.doses());
            }
            return true;
        }

        /**
         * The model miscounts weekdays, and a visit on the wrong day is easy to overlook. It is told once only,
         * because the weekday in the question may be about something else ("nhắc tôi thứ hai uống thuốc").
         */
        private String otherDayThanAsked(Map<String, Object> arguments) {
            Set<DayOfWeek> asked = AskedWeekday.in(question);
            if (weekdayChecked || asked.isEmpty() || arguments == null
                    || !(arguments.get("date") instanceof String text)) {
                return null;
            }
            LocalDate date;
            try {
                date = LocalDate.parse(text);
            } catch (DateTimeParseException invalid) {
                return null;
            }
            if (asked.contains(date.getDayOfWeek())) {
                return null;
            }
            weekdayChecked = true;
            return "Ngày " + date + " là " + AgentDates.weekday(date) + ", không phải thứ người dùng nhắc tới. "
                    + asked.stream().map(day -> today.with(TemporalAdjusters.next(day)))
                            .map(day -> AgentDates.weekday(day) + " gần nhất là " + day)
                            .collect(Collectors.joining("; "))
                    + ". Hãy gọi lại với ngày đúng.";
        }

        private String answer(AgentStepResponse step) {
            AgentReplyGuard.Result checked = guard.guard(wording(step.reply()),
                    step.followUpQuestions() == null ? List.of()
                            : step.followUpQuestions().stream().map(this::wording).toList(), doses,
                    !createdDraftIds.isEmpty(), store.confirmedDraftTypes(sessionId));
            if (Boolean.TRUE.equals(step.needsEmergency())) {
                // The server's own words: nothing may stand between the user and the call for help.
                save(AiChatEmergencyGuard.EMERGENCY_REPLY, List.of(), true, true, false);
                return null;
            }
            save(withMedicationDraft(checked.reply()), checked.followUpQuestions(),
                    checked.needsDoctor() || Boolean.TRUE.equals(step.needsDoctor()), false, false);
            return null;
        }

        /**
         * The model once answered that it could not save anything while the draft was on the screen. An answer
         * that does not ask the user to confirm gets the server's words, next to what other tools found.
         */
        private String withMedicationDraft(String reply) {
            String prepared = summaries.get(MEDICATION);
            if (prepared == null || AgentText.fold(reply).contains(CONFIRM)) {
                return reply;
            }
            return summaries.size() == 1 ? prepared : prepared + " " + reply;
        }

        /** Out of time or out of model: what the tools found is still worth showing. */
        private String finishEarly(String failure) {
            if (summaries.isEmpty()) {
                return failure;
            }
            save(String.join(" ", summaries.values()) + " " + UNFINISHED, List.of(), false, false, true);
            return null;
        }

        private void save(
                String reply, List<String> followUps, boolean needsDoctor, boolean emergency, boolean incomplete) {
            store.complete(user, runId, question, history.showDoctors(reply, doctors), new AgentRunResult(
                    followUps.stream().limit(MAX_FOLLOW_UPS)
                            .map(text -> history.showDoctors(text, doctors)).toList(),
                    needsDoctor, emergency, incomplete, List.copyOf(createdDraftIds)));
        }

        private Duration remaining() {
            return Duration.between(clock.instant(), deadline);
        }
    }
}
