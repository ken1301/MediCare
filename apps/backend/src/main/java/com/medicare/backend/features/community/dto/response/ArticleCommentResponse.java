package com.medicare.backend.features.community.dto.response;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class ArticleCommentResponse {
    private Long id;
    private Long articleId;
    private Long authorId;
    private String authorName;
    private String content;
    private String authorRole;
    private Instant createdAt;
    private String authorAvatarUrl;
    private Long parentCommentId;
    private Instant editedAt;
    /** A deleted comment kept as a placeholder because it still has replies. */
    private boolean deleted;
    private long likeCount;
    private boolean likedByMe;
    private boolean canEdit;
    private boolean canDelete;
    private boolean canReport;
    private java.util.List<ArticleCommentResponse> replies;
}
