package com.medicare.backend.features.community.dto.response;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class ArticleResponse {
    private Long id;
    private String title;
    private String content;
    private String tags;
    private String imageUrl;
    private Long authorId;
    private String authorName;
    private String authorAvatarUrl;
    private String authorRole;
    private String authorSpecialty;
    private String authorHospitalName;
    private Long authorPrivateGroupId;
    private Long authorSpecialtyGroupId;
    private Instant createdAt;
    private long likeCount;
    private long commentCount;
    private boolean likedByMe;
    private java.util.List<String> imageUrls;
    private Instant editedAt;
    private Instant pinnedAt;
    private boolean pinned;
    /** What the current user may do; the server re-checks every action. */
    private boolean canEdit;
    private boolean canDelete;
    private boolean canPin;
    private boolean canReport;
}
