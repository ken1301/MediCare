package com.medicare.backend.features.community.dto.response;

import lombok.Builder;
import lombok.Data;

/** Heart state of one comment after the current user toggled it. */
@Data
@Builder
public class CommentLikeResponse {
    private Long commentId;
    private boolean likedByMe;
    private long likeCount;
}
