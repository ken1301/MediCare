package com.medicare.backend.features.community.service;

import com.medicare.backend.features.community.enums.GroupCreationRequestStatus;

import com.medicare.backend.core.api.PageResponse;
import com.medicare.backend.features.community.dto.request.CreateArticleCommentRequest;
import com.medicare.backend.features.community.dto.request.CreateArticleRequest;
import com.medicare.backend.features.community.dto.request.CreateGroupCreationRequest;
import com.medicare.backend.features.community.dto.request.CreateGroupPostCommentRequest;
import com.medicare.backend.features.community.dto.request.CreateGroupPostRequest;
import com.medicare.backend.features.community.dto.request.ReportPostRequest;
import com.medicare.backend.features.community.dto.request.UpdateGroupMemberRoleRequest;
import com.medicare.backend.features.community.dto.response.ArticleCommentResponse;
import com.medicare.backend.features.community.dto.response.ArticleLikeResponse;
import com.medicare.backend.features.community.dto.response.ArticleResponse;
import com.medicare.backend.features.community.dto.response.ChatGroupPreviewResponse;
import com.medicare.backend.features.community.dto.response.ChatGroupResponse;
import com.medicare.backend.features.community.dto.response.GroupCreationRequestResponse;
import com.medicare.backend.features.community.dto.response.GroupGovernanceAuditLogResponse;
import com.medicare.backend.features.community.dto.response.GroupMemberResponse;
import com.medicare.backend.features.community.dto.response.GroupPostCommentResponse;
import com.medicare.backend.features.community.dto.response.GroupPostInteractionResponse;
import com.medicare.backend.features.community.dto.response.GroupPostResponse;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface CommunityKnowledgeService {
    List<ArticleResponse> getArticles();

    PageResponse<ArticleResponse> getArticlesPage(Pageable pageable);

    ArticleResponse createArticle(CreateArticleRequest request);

    ArticleLikeResponse toggleArticleLike(Long articleId);

    List<ArticleCommentResponse> getArticleComments(Long articleId);

    PageResponse<ArticleCommentResponse> getArticleCommentsPage(Long articleId, Pageable pageable);

    ArticleCommentResponse createArticleComment(Long articleId, CreateArticleCommentRequest request);

    List<ChatGroupResponse> getChatGroups(String search, String category);

    List<ChatGroupResponse> getMyChatGroups(String search);

    List<ChatGroupResponse> getDiscoverChatGroups(String search);

    PageResponse<ChatGroupResponse> getChatGroupsPage(String search, String category, Pageable pageable);

    PageResponse<ChatGroupResponse> getMyChatGroupsPage(String search, Pageable pageable);

    PageResponse<ChatGroupResponse> getDiscoverChatGroupsPage(String search, Pageable pageable);

    GroupCreationRequestResponse createGroupRequest(CreateGroupCreationRequest request);

    List<GroupCreationRequestResponse> getMyGroupRequests();

    PageResponse<GroupCreationRequestResponse> getMyGroupRequestsPage(Pageable pageable);

    List<GroupCreationRequestResponse> getAdminGroupRequests();

    PageResponse<GroupCreationRequestResponse> getAdminGroupRequestsPage(
            Pageable pageable, GroupCreationRequestStatus status);

    void approveGroupRequest(Long requestId);

    void rejectGroupRequest(Long requestId, String reason);

    ChatGroupPreviewResponse getChatGroupPreview(Long groupId);

    ChatGroupPreviewResponse joinChatGroup(Long groupId);

    void leaveChatGroup(Long groupId);

    PageResponse<GroupPostResponse> getGroupPosts(Long groupId, org.springframework.data.domain.Pageable pageable);

    PageResponse<GroupPostResponse> getMyGroupPosts(Long groupId, org.springframework.data.domain.Pageable pageable);

    PageResponse<GroupPostResponse> getPendingGroupPosts(Long groupId, org.springframework.data.domain.Pageable pageable);

    GroupPostResponse createGroupPost(Long groupId, CreateGroupPostRequest request);

    GroupPostResponse updateGroupPost(Long postId, CreateGroupPostRequest request);

    void deleteGroupPost(Long postId);

    void approveGroupPost(Long postId);

    void rejectGroupPost(Long postId, String reason);

    void reportPost(Long postId, ReportPostRequest request);

    void reportComment(Long commentId, ReportPostRequest request);

    GroupPostInteractionResponse toggleGroupPostLike(Long postId);

    PageResponse<GroupPostCommentResponse> getGroupPostComments(Long postId, org.springframework.data.domain.Pageable pageable);

    GroupPostCommentResponse createGroupPostComment(Long postId, CreateGroupPostCommentRequest request);

    List<GroupMemberResponse> getGroupMembers(Long groupId);

    PageResponse<GroupMemberResponse> getGroupMembersPage(Long groupId, String search, Pageable pageable);

    List<GroupGovernanceAuditLogResponse> getGroupGovernanceAuditLogs(Long groupId);

    PageResponse<GroupGovernanceAuditLogResponse> getGroupGovernanceAuditLogsPage(Long groupId, Pageable pageable);

    GroupMemberResponse updateGroupMemberRole(Long groupId, Long targetUserId, UpdateGroupMemberRoleRequest request);

    void kickMember(Long groupId, Long targetUserId, String reason);

    void freezeGroup(Long groupId, String reason);

    void unfreezeGroup(Long groupId, String reason);
}
