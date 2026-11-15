package com.medicare.backend.features.aichat.dto.response;

import java.util.List;

/** Public chat.v2 structure. No V1 aliases are accepted or emitted. */
public record ChatV2StructuredResponse(
        String schemaVersion,
        String intent,
        String summary,
        List<String> advice,
        String riskLevel,
        List<String> followUpQuestions,
        List<String> recommendedActions,
        ChatV2SafetyResponse safety,
        List<String> sourceRefs) {
}
