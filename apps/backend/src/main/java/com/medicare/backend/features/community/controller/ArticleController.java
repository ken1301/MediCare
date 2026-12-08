package com.medicare.backend.features.community.controller;

import com.medicare.backend.core.api.ApiResponse;
import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.community.dto.request.CreateArticleCommentRequest;
import com.medicare.backend.features.community.dto.request.CreateArticleRequest;
import com.medicare.backend.features.community.dto.request.ReportPostRequest;
import com.medicare.backend.features.community.dto.response.ArticleAuthorCardResponse;
import com.medicare.backend.features.community.dto.response.ArticleCommentResponse;
import com.medicare.backend.features.community.dto.response.ArticleLikeResponse;
import com.medicare.backend.features.community.dto.response.ArticleResponse;
import com.medicare.backend.features.community.dto.response.CommentLikeResponse;
import com.medicare.backend.features.community.service.ArticleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Health articles. Role guards here are the first gate; the service re-checks
 * ownership (a doctor manages only their own articles, an admin removes any).
 */
@RestController
@RequestMapping("/articles")
@RequiredArgsConstructor
public class ArticleController {

    private final ArticleService articleService;

    @GetMapping
    public ApiResponse<List<ArticleResponse>> getArticles() {
        return ApiResponse.success(articleService.getLegacyFeed());
    }

    @GetMapping("/v2")
    public ApiResponse<PageResponse<ArticleResponse>> getArticlesPage(
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size,
            @RequestParam(name = "authorId", required = false) Long authorId) {
        return ApiResponse.success(articleService.getFeed(authorId, page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
    public ApiResponse<ArticleResponse> getArticle(@PathVariable("id") Long id) {
        return ApiResponse.success(articleService.getArticle(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('DOCTOR', 'ADMIN')")
    public ApiResponse<ArticleResponse> createArticle(@Valid @RequestBody CreateArticleRequest request) {
        return ApiResponse.success("Đã tạo bài viết", articleService.createArticle(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('DOCTOR', 'ADMIN')")
    public ApiResponse<ArticleResponse> updateArticle(
            @PathVariable("id") Long id,
            @Valid @RequestBody CreateArticleRequest request) {
        return ApiResponse.success("Đã cập nhật bài viết", articleService.updateArticle(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('DOCTOR', 'ADMIN')")
    public ApiResponse<Void> deleteArticle(@PathVariable("id") Long id) {
        articleService.deleteArticle(id);
        return ApiResponse.success("Đã xóa bài viết", null);
    }

    @PostMapping("/{id}/pin")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<ArticleResponse> pinArticle(@PathVariable("id") Long id) {
        return ApiResponse.success("Đã ghim bài viết", articleService.setPinned(id, true));
    }

    @DeleteMapping("/{id}/pin")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<ArticleResponse> unpinArticle(@PathVariable("id") Long id) {
        return ApiResponse.success("Đã bỏ ghim bài viết", articleService.setPinned(id, false));
    }

    @PostMapping("/{id}/report")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('USER', 'DOCTOR')")
    public ApiResponse<Void> reportArticle(
            @PathVariable("id") Long id,
            @Valid @RequestBody ReportPostRequest request) {
        articleService.reportArticle(id, request);
        return ApiResponse.success("Đã gửi báo cáo", null);
    }

    @PostMapping("/{id}/like")
    @PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
    public ApiResponse<ArticleLikeResponse> toggleArticleLike(@PathVariable("id") Long id) {
        return ApiResponse.success("Đã cập nhật lượt thích", articleService.toggleArticleLike(id));
    }

    @GetMapping("/{id}/comments")
    @PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
    public ApiResponse<List<ArticleCommentResponse>> getArticleComments(@PathVariable("id") Long id) {
        return ApiResponse.success(articleService.getLegacyComments(id));
    }

    @GetMapping("/v2/{id}/comments")
    @PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
    public ApiResponse<PageResponse<ArticleCommentResponse>> getArticleCommentsPage(
            @PathVariable("id") Long id,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        return ApiResponse.success(articleService.getComments(id, page, size));
    }

    @PostMapping("/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
    public ApiResponse<ArticleCommentResponse> createArticleComment(
            @PathVariable("id") Long id,
            @Valid @RequestBody CreateArticleCommentRequest request) {
        return ApiResponse.success("Đã gửi bình luận", articleService.createComment(id, request));
    }

    @PutMapping("/comments/{commentId}")
    @PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
    public ApiResponse<ArticleCommentResponse> updateArticleComment(
            @PathVariable("commentId") Long commentId,
            @Valid @RequestBody CreateArticleCommentRequest request) {
        return ApiResponse.success("Đã sửa bình luận", articleService.updateComment(commentId, request));
    }

    @DeleteMapping("/comments/{commentId}")
    @PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
    public ApiResponse<Void> deleteArticleComment(@PathVariable("commentId") Long commentId) {
        articleService.deleteComment(commentId);
        return ApiResponse.success("Đã xóa bình luận", null);
    }

    @PostMapping("/comments/{commentId}/like")
    @PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
    public ApiResponse<CommentLikeResponse> toggleArticleCommentLike(@PathVariable("commentId") Long commentId) {
        return ApiResponse.success("Đã cập nhật lượt thích", articleService.toggleCommentLike(commentId));
    }

    @PostMapping("/comments/{commentId}/report")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('USER', 'DOCTOR')")
    public ApiResponse<Void> reportArticleComment(
            @PathVariable("commentId") Long commentId,
            @Valid @RequestBody ReportPostRequest request) {
        articleService.reportComment(commentId, request);
        return ApiResponse.success("Đã gửi báo cáo", null);
    }

    @GetMapping("/authors/{userId}")
    @PreAuthorize("hasAnyRole('USER', 'DOCTOR', 'ADMIN')")
    public ApiResponse<ArticleAuthorCardResponse> getAuthorCard(@PathVariable("userId") Long userId) {
        return ApiResponse.success(articleService.getAuthorCard(userId));
    }
}
