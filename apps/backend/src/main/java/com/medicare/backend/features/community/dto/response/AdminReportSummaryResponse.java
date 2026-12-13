package com.medicare.backend.features.community.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

@Getter
@Builder
public class AdminReportSummaryResponse {
    private Long id;
    private Long postId;
    private Long messageId;
    private Long commentId;
    private Long articleId;
    private Long articleCommentId;
    private String articleTitle;
    /** True once the reported post or comment has been removed from reader views. */
    private boolean contentRemoved;
    private String contentType;
    private Long reporterId;
    private String reporterName;
    private String reporterEmail;
    private String reason;
    private String previewText;
    private String previewImageUrl;
    private String contentAuthorName;
    private String status;
    private Long resolvedById;
    private String resolvedByName;
    private Instant resolvedAt;
    private Instant createdAt;
}
