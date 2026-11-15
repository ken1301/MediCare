package com.medicare.backend.features.aichat.dto.response;

public record ChatV2SafetyResponse(
        boolean needsDoctor,
        boolean needsEmergency,
        String disclaimer) {
}
