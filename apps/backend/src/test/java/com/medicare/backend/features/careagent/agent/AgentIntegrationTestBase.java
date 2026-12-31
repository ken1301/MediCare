package com.medicare.backend.features.careagent.agent;

import com.medicare.backend.features.aichat.dto.request.AiChatConsentGrantRequest;
import com.medicare.backend.features.aichat.enums.AiChatConsentPurpose;
import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import com.medicare.backend.features.aichat.enums.ChatMode;
import com.medicare.backend.features.aichat.service.AiChatAuthorization;
import com.medicare.backend.features.aichat.service.AiChatConsentService;
import com.medicare.backend.features.aichat.service.AiChatPolicyService;
import com.medicare.backend.features.careagent.CareAgentIntegrationTestBase;
import com.medicare.backend.features.careagent.draft.ActionDraftService;
import com.medicare.backend.features.careagent.draft.ActionDraftType;
import com.medicare.backend.features.careagent.dto.CreateActionDraftRequest;
import com.medicare.backend.features.medication.dto.request.CreateMedicationRequest;
import com.medicare.backend.features.medication.enums.MedicationFrequency;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;

/** An owner who can also give the agent consent for their own profile. */
public abstract class AgentIntegrationTestBase extends CareAgentIntegrationTestBase {

    public static final Set<AiChatDataCategory> ALL_CATEGORIES = EnumSet.of(
            AiChatDataCategory.BASIC_HEALTH, AiChatDataCategory.MEDICATION_SCHEDULE,
            AiChatDataCategory.MEDICATION_LOG, AiChatDataCategory.DOCTOR_AVAILABILITY);

    @Autowired
    protected AiChatConsentService consentService;
    @Autowired
    protected AiChatPolicyService policy;
    @Autowired
    protected ActionDraftService drafts;

    /** Returns the id of the agent consent. */
    protected Long consentToAgent(Set<AiChatDataCategory> categories) {
        AiChatConsentGrantRequest message = consent(AiChatConsentPurpose.AI_CHAT_MESSAGE_PROCESSING, Set.of());
        consentService.grant(message, UUID.randomUUID().toString());
        AiChatConsentGrantRequest agent = consent(AiChatConsentPurpose.AI_AGENT_ASSIST, categories);
        agent.setProfileId(profile.getId());
        return consentService.grant(agent, UUID.randomUUID().toString()).consent().getId();
    }

    protected AiChatAuthorization authorize() {
        return policy.authorizeRequest(owner, ChatMode.AGENT, profile.getId());
    }

    protected Long prescription(String... names) {
        List<CreateMedicationRequest> medicines = java.util.Arrays.stream(names).map(name -> {
            CreateMedicationRequest medicine = new CreateMedicationRequest();
            medicine.setMedicineName(name);
            medicine.setFrequency(MedicationFrequency.DAILY);
            medicine.setTimeSlots(List.of("08:00"));
            medicine.setStartDate(LocalDate.now(com.medicare.backend.features.careagent.agent.tool.AgentDates.ZONE));
            return medicine;
        }).toList();
        return drafts.create(profile.getId(), null, new CreateActionDraftRequest(
                ActionDraftType.MEDICATION_BATCH, null, medicines, null)).id();
    }

    private static AiChatConsentGrantRequest consent(AiChatConsentPurpose purpose, Set<AiChatDataCategory> categories) {
        AiChatConsentGrantRequest request = new AiChatConsentGrantRequest();
        request.setPurpose(purpose);
        request.setDataCategories(categories);
        request.setNoticeVersion("ai-chat-notice.v1");
        request.setAcknowledged(true);
        return request;
    }
}
