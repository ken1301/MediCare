package com.medicare.backend.features.aichat.dto.request;

import com.medicare.backend.features.aichat.enums.AiChatConsentPurpose;
import com.medicare.backend.features.aichat.enums.AiChatDataCategory;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.Set;

@Data
public class AiChatConsentGrantRequest {

    @NotNull
    private AiChatConsentPurpose purpose;

    private Long profileId;

    private Set<@NotNull AiChatDataCategory> dataCategories = Set.of();

    @NotBlank
    @Size(max = 80)
    private String noticeVersion;

    private Boolean acknowledged;

    @AssertTrue(message = "Consent acknowledgement and purpose scope are invalid")
    public boolean isPurposeScopeValid() {
        if (purpose == null) {
            return true;
        }
        Set<AiChatDataCategory> categories = dataCategories == null ? Set.of() : dataCategories;
        if (!Boolean.TRUE.equals(acknowledged)) {
            return false;
        }
        return switch (purpose) {
            case AI_CHAT_MESSAGE_PROCESSING -> profileId == null && categories.isEmpty();
            case AI_CHAT_PROFILE_CONTEXT, AI_AGENT_ASSIST -> profileId != null && profileId > 0 && !categories.isEmpty();
        };
    }
}
