package com.medicare.backend.features.careagent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** {@code prescriptionDraftId} attaches a reviewed scan so the agent may check it or change its start date. */
public record AgentMessageRequest(
        @NotBlank(message = "Vui lòng nhập nội dung.")
        @Size(max = 4000, message = "Nội dung không được vượt quá 4000 ký tự") String message,
        @NotNull @Positive Long profileId,
        @Positive Long conversationId,
        @Positive Long prescriptionDraftId) {}
