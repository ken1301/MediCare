package com.medicare.backend.features.careagent.agent.tool;

import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import java.util.List;
import java.util.Set;

/** Who a tool acts for. Built by the server from the session; the model cannot influence any of it. */
public record AgentToolContext(
        Long userId,
        Long profileId,
        Long familyId,
        Set<AiChatDataCategory> categories,
        Long prescriptionDraftId,
        DoctorRefs doctors,
        List<Long> createdDraftIds) {
}
