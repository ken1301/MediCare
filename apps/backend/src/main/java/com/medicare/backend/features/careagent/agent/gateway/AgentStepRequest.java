package com.medicare.backend.features.careagent.agent.gateway;

import com.medicare.backend.features.aichat.dto.request.ChatV2HistoryTurn;
import java.util.List;

/** agent.v1 request. Carries no id, name or contact detail of anyone. */
public record AgentStepRequest(
        String schemaVersion,
        String message,
        String today,
        String weekday,
        List<String> tools,
        boolean hasPrescription,
        boolean mustAnswer,
        long timeoutMs,
        List<ChatV2HistoryTurn> history,
        List<AgentToolExchange> toolResults) {

    public static final String SCHEMA_VERSION = "agent.v1";
}
