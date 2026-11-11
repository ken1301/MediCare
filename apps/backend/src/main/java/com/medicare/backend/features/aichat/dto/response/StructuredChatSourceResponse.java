package com.medicare.backend.features.aichat.dto.response;

import com.fasterxml.jackson.annotation.JsonAlias;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StructuredChatSourceResponse {
    private String ref;
    private String title;
    private String url;
    @JsonAlias("reviewed_at")
    private String reviewedAt;
}
