package com.medicare.backend.features.community.service;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.community.dto.request.CreateArticleCommentRequest;
import com.medicare.backend.features.community.dto.request.CreateArticleRequest;
import com.medicare.backend.features.community.dto.request.ReportPostRequest;
import com.medicare.backend.features.community.dto.response.ArticleAuthorCardResponse;
import com.medicare.backend.features.community.dto.response.ArticleCommentResponse;
import com.medicare.backend.features.community.dto.response.ArticleLikeResponse;
import com.medicare.backend.features.community.dto.response.ArticleResponse;
import com.medicare.backend.features.community.dto.response.CommentLikeResponse;

import java.util.List;

/**
 * Health articles ("Cẩm nang"): the public feed, article management by doctors
 * and admins, comment threads, hearts, reports and the author card that links
 * an article to booking a consultation.
 */
public interface ArticleService {

    PageResponse<ArticleResponse> getFeed(Long authorId, int page, int size);

    List<ArticleResponse> getLegacyFeed();

    ArticleResponse getArticle(Long articleId);

    ArticleResponse createArticle(CreateArticleRequest request);

    ArticleResponse updateArticle(Long articleId, CreateArticleRequest request);

    void deleteArticle(Long articleId);

    ArticleResponse setPinned(Long articleId, boolean pinned);

    void reportArticle(Long articleId, ReportPostRequest request);

    ArticleLikeResponse toggleArticleLike(Long articleId);

    PageResponse<ArticleCommentResponse> getComments(Long articleId, int page, int size);

    List<ArticleCommentResponse> getLegacyComments(Long articleId);

    ArticleCommentResponse createComment(Long articleId, CreateArticleCommentRequest request);

    ArticleCommentResponse updateComment(Long commentId, CreateArticleCommentRequest request);

    void deleteComment(Long commentId);

    CommentLikeResponse toggleCommentLike(Long commentId);

    void reportComment(Long commentId, ReportPostRequest request);

    ArticleAuthorCardResponse getAuthorCard(Long userId);
}
