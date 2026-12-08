package com.medicare.backend.features.community.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.features.community.dto.request.ReportPostRequest;
import com.medicare.backend.features.community.service.CommunityKnowledgeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import com.medicare.backend.features.community.dto.request.CreateGroupPostCommentRequest;
import com.medicare.backend.features.community.dto.response.CommentLikeResponse;
import com.medicare.backend.features.community.dto.response.GroupPostCommentResponse;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/posts")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
public class GroupPostController {

    private final CommunityKnowledgeService communityKnowledgeService;

    @PostMapping("/{postId}/report")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Void> reportPost(
            @PathVariable("postId") Long postId,
            @Valid @RequestBody ReportPostRequest request) {
        communityKnowledgeService.reportPost(postId, request);
        return ApiResponse.success("Đã gửi báo cáo vi phạm", null);
    }

    @PostMapping("/comments/{commentId}/report")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Void> reportComment(
            @PathVariable("commentId") Long commentId,
            @Valid @RequestBody ReportPostRequest request) {
        communityKnowledgeService.reportComment(commentId, request);
        return ApiResponse.success("Đã gửi báo cáo vi phạm", null);
    }

    @PutMapping("/comments/{commentId}")
    public ApiResponse<GroupPostCommentResponse> updateComment(
            @PathVariable("commentId") Long commentId,
            @Valid @RequestBody CreateGroupPostCommentRequest request) {
        return ApiResponse.success("Đã sửa bình luận",
                communityKnowledgeService.updateGroupPostComment(commentId, request));
    }

    @DeleteMapping("/comments/{commentId}")
    public ApiResponse<Void> deleteComment(@PathVariable("commentId") Long commentId) {
        communityKnowledgeService.deleteOwnGroupPostComment(commentId);
        return ApiResponse.success("Đã xóa bình luận", null);
    }

    @PostMapping("/comments/{commentId}/like")
    public ApiResponse<CommentLikeResponse> toggleCommentLike(@PathVariable("commentId") Long commentId) {
        return ApiResponse.success("Đã cập nhật lượt thích",
                communityKnowledgeService.toggleGroupPostCommentLike(commentId));
    }
}
