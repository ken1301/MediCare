package com.medicare.backend.features.aichat.dto.response;

/** Minimal upstream envelope. Python generated identifiers are intentionally not accepted. */
public record ChatV2GatewayResponse(
        String reply,
        ChatV2GatewayStructuredResponse structured) {
}
