package com.medicare.backend.features.booking.dto.response;

public record ConsultationSocketErrorResponse(
        Long threadId,
        String code,
        String message,
        boolean retryable
) {
}
