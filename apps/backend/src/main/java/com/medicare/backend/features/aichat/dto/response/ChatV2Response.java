package com.medicare.backend.features.aichat.dto.response;

import com.medicare.backend.features.aichat.enums.ChatMode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Public response. IDs are assigned by the backend persistence layer. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatV2Response {
    private Long conversationId;
    private Long messageId;
    private ChatMode modeApplied;
    private Long contextProfileId;
    private String reply;
    private ChatV2StructuredResponse structured;
    private List<ChatV2Source> sources;
}
