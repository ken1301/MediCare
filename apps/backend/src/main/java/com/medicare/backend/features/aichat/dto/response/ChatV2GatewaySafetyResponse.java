package com.medicare.backend.features.aichat.dto.response;

public record ChatV2GatewaySafetyResponse(
        Boolean needsDoctor,
        Boolean needsEmergency,
        String disclaimer) {
}
