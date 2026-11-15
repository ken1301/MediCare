package com.medicare.backend.features.aichat.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.time.LocalDate;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChatV2Source(
        String ref,
        Kind kind,
        String title,
        Instant updatedAt,
        String url,
        LocalDate reviewedAt) {

    public enum Kind {
        PROFILE,
        KNOWLEDGE
    }
}
