package com.medicare.backend.features.careagent.dto;

import java.util.List;

/** {@code stage} is THINKING or the tool being used, while {@code status} is RUNNING. */
public record AgentRunResponse(
        Long runId,
        Long conversationId,
        String status,
        String stage,
        String reply,
        List<String> followUpQuestions,
        boolean needsDoctor,
        boolean needsEmergency,
        boolean incomplete,
        List<Long> draftIds,
        String errorCode) {}
