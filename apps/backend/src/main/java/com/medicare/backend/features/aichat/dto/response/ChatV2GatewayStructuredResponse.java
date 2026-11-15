package com.medicare.backend.features.aichat.dto.response;

import java.util.List;

/** Exact chat.v2 payload expected from the AI service. */
public record ChatV2GatewayStructuredResponse(
        String schemaVersion,
        String intent,
        String summary,
        List<String> advice,
        String riskLevel,
        List<String> followUpQuestions,
        List<String> recommendedActions,
        ChatV2GatewaySafetyResponse safety,
        List<String> sourceRefs,
        String contextUsed) {
}
