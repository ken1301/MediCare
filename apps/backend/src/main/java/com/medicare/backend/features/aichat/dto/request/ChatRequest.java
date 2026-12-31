package com.medicare.backend.features.aichat.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import com.medicare.backend.features.aichat.enums.ChatMode;

@Data
public class ChatRequest {
    @NotBlank(message = "Nội dung chat không được để trống")
    @Size(max = 4000, message = "Nội dung chat không được vượt quá 4000 ký tự")
    private String message;
    private Long conversationId;

    @NotNull(message = "Chat mode is required")
    private ChatMode mode;
    private Long profileId;

    @AssertTrue(message = "PROFILE requires a profileId; GENERAL must not include one")
    public boolean isModeProfileBindingValid() {
        if (mode == null) {
            return true;
        }
        return switch (mode) {
            case GENERAL -> profileId == null;
            case PROFILE -> profileId != null && profileId > 0;
            case AGENT -> false;
        };
    }
}
