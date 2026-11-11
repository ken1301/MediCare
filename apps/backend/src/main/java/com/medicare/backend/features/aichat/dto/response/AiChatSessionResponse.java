package com.medicare.backend.features.aichat.dto.response;

import lombok.Builder;
import lombok.Value;

import java.time.Instant;

@Value
@Builder
public class AiChatSessionResponse {
    Long id;
    String title;
    String status;
    Instant createdAt;
    Instant updatedAt;
}
