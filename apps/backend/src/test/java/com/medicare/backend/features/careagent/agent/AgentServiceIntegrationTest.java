package com.medicare.backend.features.careagent.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.medicare.backend.core.exception.DependencyUnavailableException;
import com.medicare.backend.core.exception.RateLimitExceededException;
import com.medicare.backend.core.exception.ResourceNotFoundException;
import com.medicare.backend.core.exception.UpstreamServiceException;
import com.medicare.backend.features.ai.AiGatewayClient;
import com.medicare.backend.features.ai.AiQuotaService;
import com.medicare.backend.features.aichat.exception.AiChatContextMismatchException;
import com.medicare.backend.features.aichat.repository.AiChatMessageRepository;
import com.medicare.backend.features.aichat.service.AiChatEmergencyGuard;
import com.medicare.backend.features.aichat.service.AiChatReadiness;
import com.medicare.backend.features.careagent.agent.gateway.AgentStepRequest;
import com.medicare.backend.features.careagent.agent.gateway.AgentStepResponse;
import com.medicare.backend.features.careagent.draft.ActionDraftConfirmService;
import com.medicare.backend.features.careagent.draft.ActionDraftRepository;
import com.medicare.backend.features.careagent.draft.ActionDraftStatus;
import com.medicare.backend.features.careagent.dto.AgentMessageRequest;
import com.medicare.backend.features.careagent.dto.AgentRunResponse;
import com.medicare.backend.features.careagent.dto.ConfirmActionDraftRequest;
import com.medicare.backend.features.careagent.agent.tool.AgentDates;
import com.medicare.backend.features.family.context.FamilyRequestContext;
import com.medicare.backend.features.family.entity.Family;
import com.medicare.backend.features.family.entity.FamilyMember;
import com.medicare.backend.features.family.enums.FamilyRole;
import com.medicare.backend.features.family.repository.FamilyMemberRepository;
import com.medicare.backend.features.family.repository.FamilyRepository;
import com.medicare.backend.features.healthprofile.entity.HealthProfile;
import com.medicare.backend.features.auth.enums.Gender;
import com.medicare.backend.features.medication.enums.MedicationStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** The real service, background threads, tools and database; only the model, quota and switches are fake. */
@TestPropertySource(properties = {
        "app.features.care-agent-enabled=true",
        "spring.datasource.url=${test.datasource.url:jdbc:h2:mem:care-agent-api;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}"})
@AutoConfigureMockMvc
class AgentServiceIntegrationTest extends AgentIntegrationTestBase {

    @MockitoBean
    private AiGatewayClient gateway;
    @MockitoBean
    private AiQuotaService quota;
    @MockitoBean
    private AiChatReadiness readiness;
    @Autowired
    private MockMvc mvc;
    @Autowired
    private AgentService service;
    @Autowired
    private AiChatMessageRepository messages;
    @Autowired
    private ActionDraftRepository draftRows;
    @Autowired
    private ActionDraftConfirmService confirmations;
    @Autowired
    private FamilyRepository families;
    @Autowired
    private FamilyMemberRepository members;

    private final List<AgentStepRequest> asked = new CopyOnWriteArrayList<>();
    private final CountDownLatch release = new CountDownLatch(1);

    @BeforeEach
    void ready() {
        when(readiness.isReady()).thenReturn(true);
        consentToAgent(ALL_CATEGORIES);
        model(request -> answer("Chào bạn."));
    }

    @AfterEach
    void letGo() {
        release.countDown();
        FamilyRequestContext.clear();
    }

    @Test
    void answerArrivesInTheBackgroundAndTheConversationContinues() throws Exception {
        medicine("Hapacol", MedicationStatus.ACTIVE, null);
        model(request -> request.toolResults().isEmpty()
                ? tool("get_medication_schedule", Map.of("date", AgentDates.today().toString()))
                : answer("Hôm nay chưa có liều nào."));

        AgentRunResponse sent = send("k1", "Hôm nay uống gì?", null, null);
        AgentRunResponse done = finished(sent);

        assertThat(sent.reply()).isNull();
        assertThat(done.status()).isEqualTo("COMPLETED");
        assertThat(done.reply()).isEqualTo("Hôm nay chưa có liều nào.");
        verify(quota, times(1)).checkQuota(owner.getId(), AiQuotaService.OPERATION_CHAT);

        AgentRunResponse next = finished(send("k2", "Còn ngày mai?", sent.conversationId(), null));
        assertThat(next.conversationId()).isEqualTo(sent.conversationId());
        assertThat(asked.get(asked.size() - 1).history()).extracting("content")
                .containsExactly("Hôm nay uống gì?", "Hôm nay chưa có liều nào.");
    }

    @Test
    void aFamilyProfileWorksWithAndWithoutTheFamilyHeader() throws Exception {
        Family family = families.saveAndFlush(Family.builder().name("Family").owner(owner).build());
        members.saveAndFlush(FamilyMember.builder().family(family).user(owner).role(FamilyRole.OWNER).build());
        profile = profiles.saveAndFlush(HealthProfile.builder()
                .family(family).fullName("Child").gender(Gender.OTHER).isChild(true).build());
        FamilyRequestContext.set(family.getId(), FamilyRole.OWNER);
        consentToAgent(ALL_CATEGORIES);

        AgentRunResponse first = finished(send("k1", "Chào", null, null));
        assertThat(first.reply()).isEqualTo("Chào bạn.");

        FamilyRequestContext.clear();
        AgentRunResponse second = finished(send("k2", "Chào", first.conversationId(), null));
        assertThat(second.status()).isEqualTo("COMPLETED");
        assertThat(second.conversationId()).isEqualTo(first.conversationId());
        FamilyRequestContext.clear();
        assertThat(service.get(second.runId()).reply()).isEqualTo("Chào bạn.");
    }

    @Test
    void noFamilyIsLeftOnTheThreadForTheNextRequest() throws Exception {
        Family family = families.saveAndFlush(Family.builder().name("Family").owner(owner).build());
        members.saveAndFlush(FamilyMember.builder().family(family).user(owner).role(FamilyRole.OWNER).build());
        profile = profiles.saveAndFlush(HealthProfile.builder()
                .family(family).fullName("Child").gender(Gender.OTHER).isChild(true).build());
        FamilyRequestContext.set(family.getId(), FamilyRole.OWNER);
        consentToAgent(ALL_CATEGORIES);
        FamilyRequestContext.clear();

        // MockMvc answers on this thread, as Tomcat does on a pooled one.
        mvc.perform(post("/agent/messages").with(user(owner.getEmail()).roles("USER"))
                .header("X-Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"Tôi khó thở\",\"profileId\":" + profile.getId() + "}"))
                .andExpect(status().isAccepted());

        assertThat(FamilyRequestContext.getFamilyId()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/agent/runs/1", "/action-drafts/1"})
    void aFamilyOneIsNotInIsRefused(String path) throws Exception {
        mvc.perform(get(path).with(user(owner.getEmail()).roles("USER")).header("X-Family-Id", "999999"))
                .andExpect(status().isForbidden());
    }

    @Test
    void personalNumbersNeverReachTheModel() throws Exception {
        finished(send("k1", "Gọi tôi số 0912345678", null, null));

        assertThat(asked.get(0).message()).isEqualTo("Gọi tôi số [số điện thoại]");
    }

    @Test
    void emergencyAnswersWhenQuotaIsUsedUp() {
        doThrow(new RateLimitExceededException("hết lượt")).when(quota).checkQuota(any(), anyString());

        AgentRunResponse answered = send("k1", "Con tôi khó thở", null, null);

        assertThat(answered.status()).isEqualTo("COMPLETED");
        assertThat(answered.reply()).isEqualTo(AiChatEmergencyGuard.EMERGENCY_REPLY);
        assertThat(answered.needsEmergency()).isTrue();
        assertThat(answered.needsDoctor()).isTrue();
        assertThatThrownBy(() -> send("k2", "Hôm nay uống gì?", null, null))
                .isInstanceOf(RateLimitExceededException.class);
        verify(gateway, never()).agentStep(any(), any());
    }

    @Test
    void emergencyAnswersWhenTheModelIsDown() throws Exception {
        model(request -> {
            throw new UpstreamServiceException("down");
        });

        assertThat(send("k1", "Bé bị co giật", null, null).needsEmergency()).isTrue();
        AgentRunResponse ordinary = finished(send("k2", "Hôm nay uống gì?", null, null));
        assertThat(ordinary.status()).isEqualTo("FAILED");
        assertThat(ordinary.errorCode()).isEqualTo("AI_UNAVAILABLE");
    }

    @Test
    void emergencyStopsTheRunningTurn() throws Exception {
        CountDownLatch thinking = blockedModel();
        AgentRunResponse running = send("k1", "Hôm nay uống gì?", null, null);
        assertThat(thinking.await(10, TimeUnit.SECONDS)).isTrue();

        AgentRunResponse emergency = send("k2", "Tôi đau ngực", running.conversationId(), null);

        assertThat(emergency.needsEmergency()).isTrue();
        assertThat(emergency.conversationId()).isEqualTo(running.conversationId());
        assertThat(service.get(running.runId()).status()).isEqualTo("CANCELLED");
        release.countDown();
        assertThat(texts(running)).containsExactly("Tôi đau ngực", AiChatEmergencyGuard.EMERGENCY_REPLY);
    }

    @Test
    void retryWithTheSameKeyDoesNotSpendQuota() throws Exception {
        AgentRunResponse first = finished(send("k1", "Chào", null, null));

        AgentRunResponse again = send("k1", "Chào", null, null);

        assertThat(again.runId()).isEqualTo(first.runId());
        assertThat(again.reply()).isEqualTo("Chào bạn.");
        verify(quota, times(1)).checkQuota(any(), anyString());
        assertThat(asked).hasSize(1);
    }

    @Test
    void cancelDuringTheModelCallDiscardsTheAnswer() throws Exception {
        CountDownLatch thinking = blockedModel();
        AgentRunResponse running = send("k1", "Hôm nay uống gì?", null, null);
        assertThat(thinking.await(10, TimeUnit.SECONDS)).isTrue();

        assertThat(service.cancel(running.runId()).status()).isEqualTo("CANCELLED");
        release.countDown();
        // The same session accepts the next question at once.
        model(request -> answer("Được."));
        AgentRunResponse next = finished(send("k2", "Ngày mai thì sao?", running.conversationId(), null));

        assertThat(next.status()).isEqualTo("COMPLETED");
        assertThat(texts(running)).containsExactly("Ngày mai thì sao?", "Được.");
    }

    @Test
    void progressIsVisibleWhileRunning() throws Exception {
        CountDownLatch thinking = blockedModel();
        AgentRunResponse running = send("k1", "Hôm nay uống gì?", null, null);
        assertThat(thinking.await(10, TimeUnit.SECONDS)).isTrue();

        AgentRunResponse progress = service.get(running.runId());

        assertThat(progress.status()).isEqualTo("RUNNING");
        assertThat(progress.stage()).isEqualTo("THINKING");
        assertThat(progress.reply()).isNull();
    }

    @Test
    void fullQueueAnswersBusy() {
        blockedModel();
        List<AgentRunResponse> accepted = new ArrayList<>();
        for (int index = 0; index < 24; index++) {
            accepted.add(send("fill-" + index, "Hôm nay uống gì?", null, null));
        }

        assertThatThrownBy(() -> send("last", "Hôm nay uống gì?", null, null))
                .isInstanceOf(DependencyUnavailableException.class);
        assertThat(send("last", "Hôm nay uống gì?", null, null).errorCode()).isEqualTo("BUSY");
        // A warning never waits in the queue.
        assertThat(send("sos", "Tôi khó thở", null, null).needsEmergency()).isTrue();

        accepted.forEach(run -> service.cancel(run.runId()));
    }

    @Test
    void medicineSpokenInTheMessageCreatesNoDraft() throws Exception {
        model(request -> request.toolResults().isEmpty()
                ? tool("prepare_medication_draft", Map.of("startDate", AgentDates.today().toString()))
                : answer("Bạn quét đơn trước nhé."));

        AgentRunResponse done = finished(send("k1", "Thêm Panadol 2 viên mỗi ngày", null, null));

        assertThat(done.draftIds()).isEmpty();
        assertThat(draftRows.findAll()).noneMatch(draft -> draft.getCreatorUserId().equals(owner.getId()));
    }

    @Test
    void savingHappensOnlyThroughConfirm() throws Exception {
        Long scanned = prescription("Hapacol 500");
        model(request -> request.toolResults().isEmpty()
                ? tool("prepare_medication_draft", Map.of("startDate", AgentDates.today().plusDays(1).toString()))
                : answer("Mình đã lưu lịch thuốc."));

        AgentRunResponse done = finished(send("k1", "Bắt đầu từ ngày mai", null, scanned));

        assertThat(done.reply()).isEqualTo(AgentReplyGuard.PREPARED_ONLY);
        assertThat(medications.findAllByHealthProfileId(profile.getId())).isEmpty();
        assertThat(drafts.get(scanned).status()).isEqualTo(ActionDraftStatus.CANCELLED);
        Long prepared = done.draftIds().get(0);
        confirmations.confirm(prepared,
                new ConfirmActionDraftRequest(drafts.get(prepared).check().checkHash(), List.of(), null));
        assertThat(medications.findAllByHealthProfileId(profile.getId())).hasSize(1);
    }

    @Test
    void anotherUsersRunIsNotFoundAndRevokedConsentHidesTheAnswer() throws Exception {
        AgentRunResponse done = finished(send("k1", "Chào", null, null));
        signInAs(newUser());
        assertThatThrownBy(() -> service.get(done.runId())).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.cancel(done.runId())).isInstanceOf(ResourceNotFoundException.class);

        signInAs(owner);
        consentService.list(profile.getId()).forEach(consent -> consentService.revoke(consent.getId()));
        assertThatThrownBy(() -> service.get(done.runId())).isInstanceOf(AiChatContextMismatchException.class);
    }

    private AgentRunResponse send(String key, String text, Long conversationId, Long prescriptionDraftId) {
        return service.send(new AgentMessageRequest(text, profile.getId(), conversationId, prescriptionDraftId),
                key + "-" + UUID.nameUUIDFromBytes(owner.getEmail().getBytes()));
    }

    private AgentRunResponse finished(AgentRunResponse run) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        AgentRunResponse current = service.get(run.runId());
        while ("RUNNING".equals(current.status()) && System.nanoTime() < deadline) {
            Thread.sleep(20);
            current = service.get(run.runId());
        }
        assertThat(current.status()).isNotEqualTo("RUNNING");
        return current;
    }

    private List<String> texts(AgentRunResponse run) {
        return messages.findBySessionIdOrderByCreatedAtAsc(run.conversationId()).stream()
                .map(message -> message.getContent()).toList();
    }

    private CountDownLatch blockedModel() {
        CountDownLatch thinking = new CountDownLatch(1);
        model(request -> {
            thinking.countDown();
            try {
                release.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            }
            return answer("Trả lời muộn.");
        });
        return thinking;
    }

    private void model(Function<AgentStepRequest, AgentStepResponse> behaviour) {
        when(gateway.agentStep(any(), any())).thenAnswer(call -> {
            asked.add(call.getArgument(0));
            return behaviour.apply(call.getArgument(0));
        });
    }

    private static AgentStepResponse tool(String name, Map<String, Object> arguments) {
        return new AgentStepResponse("tool", name, arguments, null, null, null, null);
    }

    private static AgentStepResponse answer(String reply) {
        return new AgentStepResponse("answer", null, null, reply, List.of(), false, false);
    }
}
