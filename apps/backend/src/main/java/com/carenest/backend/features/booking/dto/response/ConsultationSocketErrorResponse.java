package com.carenest.backend.features.booking.dto.response;

public record ConsultationSocketErrorResponse(
        Long threadId,
        String code,
        String message,
        boolean retryable
) {
}
