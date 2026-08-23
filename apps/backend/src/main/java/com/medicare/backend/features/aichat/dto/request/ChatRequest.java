package com.medicare.backend.features.aichat.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ChatRequest {
    @NotBlank(message = "Nội dung chat không được để trống")
    @Size(max = 4000, message = "Nội dung chat không được vượt quá 4000 ký tự")
    private String message;
    private Long conversationId;
}
