package com.medicare.backend.features.community;

import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.community.controller.AdminModerationController;
import com.medicare.backend.features.community.controller.ArticleController;
import com.medicare.backend.features.community.controller.GroupCreationRequestController;
import com.medicare.backend.features.community.dto.request.CreateArticleRequest;
import com.medicare.backend.features.community.dto.request.CreateGroupCreationRequest;
import com.medicare.backend.features.community.entity.Article;
import com.medicare.backend.features.community.enums.GroupCreationRequestStatus;
import com.medicare.backend.features.community.enums.PostStatus;
import com.medicare.backend.features.community.repository.ChatGroupRepository;
import com.medicare.backend.features.community.repository.ArticleCommentRepository;
import com.medicare.backend.features.community.repository.ArticleRepository;
import com.medicare.backend.features.community.repository.GroupPostCommentRepository;
import com.medicare.backend.features.community.repository.GroupCreationRequestRepository;
import com.medicare.backend.features.community.repository.GroupPostRepository;
import jakarta.persistence.Column;
import jakarta.persistence.Lob;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestParam;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommunityModuleContractTest {

    @Test
    void systemRoles_includeDoctor() {
        assertNotNull(Role.valueOf("DOCTOR"));
    }

    @Test
    void createArticle_isRestrictedToDoctorOrAdmin() throws NoSuchMethodException {
        Method method = ArticleController.class.getMethod("createArticle", CreateArticleRequest.class);
        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);

        assertNotNull(preAuthorize);
        assertTrue(preAuthorize.value().contains("DOCTOR"));
        assertTrue(preAuthorize.value().contains("ADMIN"));
    }

    @Test
    void articleContent_usesPostgresTextMappingInsteadOfLobOid() throws NoSuchFieldException {
        Field content = Article.class.getDeclaredField("content");
        Column column = content.getAnnotation(Column.class);

        assertNotNull(column);
        assertTrue(column.columnDefinition().equalsIgnoreCase("TEXT"));
        assertFalse(content.isAnnotationPresent(Lob.class));
    }

    @Test
    void createGroupRequest_isRestrictedToDoctor() throws NoSuchMethodException {
        Method method = GroupCreationRequestController.class.getMethod("createGroupRequest", CreateGroupCreationRequest.class);
        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);

        assertNotNull(preAuthorize);
        assertTrue(preAuthorize.value().contains("DOCTOR"));
    }

    @Test
    void myGroupRequestsEndpoint_isRestrictedToDoctor() throws NoSuchMethodException {
        Method method = GroupCreationRequestController.class.getMethod("getMyGroupRequests");
        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);

        assertNotNull(preAuthorize);
        assertTrue(preAuthorize.value().contains("DOCTOR"));
    }

    @Test
    void versionedGroupRequestLists_preserveRoleBoundaries() throws NoSuchMethodException {
        Method mine = GroupCreationRequestController.class.getMethod("getMyGroupRequestsPage", Pageable.class);
        Method admin = GroupCreationRequestController.class.getMethod(
                "getAdminGroupRequestsPage", GroupCreationRequestStatus.class, Pageable.class);

        assertTrue(mine.getAnnotation(PreAuthorize.class).value().contains("DOCTOR"));
        assertTrue(admin.getAnnotation(PreAuthorize.class).value().contains("ADMIN"));
        RequestParam statusFilter = admin.getParameters()[0].getAnnotation(RequestParam.class);
        assertNotNull(statusFilter);
        assertEquals("status", statusFilter.name());
        assertFalse(statusFilter.required());
    }

    @Test
    void adminGroupRequestReviewEndpoints_requireAdmin() throws NoSuchMethodException {
        Method approveMethod = GroupCreationRequestController.class.getMethod("approveGroupRequest", Long.class);
        Method rejectMethod = GroupCreationRequestController.class.getMethod("rejectGroupRequest", Long.class, String.class);

        PreAuthorize approveAuthorize = approveMethod.getAnnotation(PreAuthorize.class);
        PreAuthorize rejectAuthorize = rejectMethod.getAnnotation(PreAuthorize.class);

        assertNotNull(approveAuthorize);
        assertNotNull(rejectAuthorize);
        assertTrue(approveAuthorize.value().contains("ADMIN"));
        assertTrue(rejectAuthorize.value().contains("ADMIN"));
    }

    @Test
    void adminModerationController_isRestrictedToAdmin() {
        PreAuthorize preAuthorize = AdminModerationController.class.getAnnotation(PreAuthorize.class);

        assertNotNull(preAuthorize);
        assertTrue(preAuthorize.value().contains("ADMIN"));
    }

    @Test
    void findAllByChatGroupIdAndStatusOrderByCreatedAtDesc_hasFetchAndCountQueryContract() throws NoSuchMethodException {
        Method method = GroupPostRepository.class.getMethod(
                "findAllByChatGroupIdAndStatusOrderByCreatedAtDesc",
                Long.class, PostStatus.class, Pageable.class
        );
        Query query = method.getAnnotation(Query.class);

        assertNotNull(query);
        assertTrue(query.value().contains("JOIN FETCH post.author"));
        assertTrue(query.value().contains("JOIN FETCH post.chatGroup"));
        assertTrue(query.value().contains("LEFT JOIN FETCH post.replyToPost"));
        assertTrue(query.value().contains("ORDER BY post.createdAt DESC, post.id DESC"));
        assertTrue(query.countQuery().contains("COUNT(post)"));
        assertFalse(query.countQuery().contains("FETCH"));
        assertTrue(query.countQuery().contains("post.chatGroup.id = :chatGroupId"));
        assertTrue(query.countQuery().contains("post.status = :status"));
    }

    @Test
    void findAllByChatGroupIdAndAuthorIdOrderByCreatedAtDesc_hasFetchAndCountQueryContract() throws NoSuchMethodException {
        Method method = GroupPostRepository.class.getMethod(
                "findAllByChatGroupIdAndAuthorIdOrderByCreatedAtDesc",
                Long.class, Long.class, Pageable.class
        );
        Query query = method.getAnnotation(Query.class);

        assertNotNull(query);
        assertTrue(query.value().contains("JOIN FETCH post.author"));
        assertTrue(query.value().contains("JOIN FETCH post.chatGroup"));
        assertTrue(query.value().contains("LEFT JOIN FETCH post.replyToPost"));
        assertTrue(query.value().contains("ORDER BY post.createdAt DESC, post.id DESC"));
        assertTrue(query.countQuery().contains("COUNT(post)"));
        assertFalse(query.countQuery().contains("FETCH"));
        assertTrue(query.countQuery().contains("post.chatGroup.id = :chatGroupId"));
        assertTrue(query.countQuery().contains("post.author.id = :authorId"));
    }

    @Test
    void findByGroupPostIdOrderByCreatedAtDesc_hasFetchAndCountQueryContract() throws NoSuchMethodException {
        Method method = GroupPostCommentRepository.class.getMethod(
                "findByGroupPostIdOrderByCreatedAtDesc",
                Long.class, Pageable.class
        );
        Query query = method.getAnnotation(Query.class);

        assertNotNull(query);
        assertTrue(query.value().contains("JOIN FETCH c.author"));
        assertTrue(query.value().contains("JOIN FETCH c.groupPost"));
        assertTrue(query.value().contains("c.deletedAt IS NULL"));
        assertTrue(query.value().contains("ORDER BY c.createdAt DESC, c.id DESC"));
        assertTrue(query.countQuery().contains("COUNT(c)"));
        assertFalse(query.countQuery().contains("FETCH"));
        assertTrue(query.countQuery().contains("c.groupPost.id = :groupPostId"));
        assertTrue(query.countQuery().contains("c.deletedAt IS NULL"));
    }

    @Test
    void governanceAuditLogQuery_requiresPageableAndKeepsRecentFetchPlan() throws NoSuchMethodException {
        Method method = com.medicare.backend.features.community.repository.GroupGovernanceAuditLogRepository.class
                .getMethod("findRecentByGroupIdWithUsers", Long.class, Pageable.class);
        Query query = method.getAnnotation(Query.class);

        assertNotNull(query);
        assertTrue(query.value().contains("JOIN FETCH audit.actor"));
        assertTrue(query.value().contains("LEFT JOIN FETCH audit.targetUser"));
        assertTrue(query.value().contains("ORDER BY audit.createdAt DESC"));

        Method pagedMethod = com.medicare.backend.features.community.repository.GroupGovernanceAuditLogRepository.class
                .getMethod("findPageByGroupIdWithUsers", Long.class, Pageable.class);
        Query pagedQuery = pagedMethod.getAnnotation(Query.class);
        assertNotNull(pagedQuery);
        assertTrue(pagedQuery.value().contains("ORDER BY audit.createdAt DESC, audit.id DESC"));
        assertTrue(pagedQuery.countQuery().contains("COUNT(audit)"));
        assertFalse(pagedQuery.countQuery().contains("FETCH"));
    }

    @Test
    void groupPostCommentCount_excludesModeratedComments() throws NoSuchMethodException {
        assertNotNull(GroupPostCommentRepository.class.getMethod(
                "countByGroupPostIdAndDeletedAtIsNull", Long.class
        ));
    }

    @Test
    void findByIsPrivateFalseAndCategoryInIgnoreCase_hasOrderByAndCategoryInContract() throws NoSuchMethodException {
        Method method = ChatGroupRepository.class.getMethod(
                "findByIsPrivateFalseAndCategoryInIgnoreCase",
                Collection.class
        );
        Query query = method.getAnnotation(Query.class);

        assertNotNull(query);
        assertTrue(query.value().contains("ORDER BY g.id ASC"));
        assertTrue(query.value().toLowerCase().contains("lower(g.category) in :categories"));
    }

    @Test
    void versionedGroupQueries_arePageableAndFilterMembershipInDatabase() throws NoSuchMethodException {
        Method visible = ChatGroupRepository.class.getMethod(
                "searchVisibleGroups", String.class, String.class, Long.class, boolean.class, Pageable.class);
        Method discoverable = ChatGroupRepository.class.getMethod(
                "searchDiscoverableGroups", String.class, Long.class, Pageable.class);
        Method mine = com.medicare.backend.features.community.repository.UserGroupMembershipRepository.class
                .getMethod("searchByUserId", Long.class, String.class, Pageable.class);

        Query visibleQuery = visible.getAnnotation(Query.class);
        Query discoverableQuery = discoverable.getAnnotation(Query.class);
        Query mineQuery = mine.getAnnotation(Query.class);

        assertNotNull(visibleQuery);
        assertNotNull(discoverableQuery);
        assertNotNull(mineQuery);
        assertTrue(visibleQuery.value().contains("EXISTS"));
        assertTrue(visibleQuery.value().contains("ORDER BY g.name ASC, g.id ASC"));
        assertTrue(discoverableQuery.value().contains("NOT EXISTS"));
        assertTrue(discoverableQuery.value().contains("g.isPrivate = false"));
        assertTrue(mineQuery.value().contains("membership.user.id = :userId"));
        assertTrue(visibleQuery.countQuery().contains("COUNT(g)"));
        assertTrue(discoverableQuery.countQuery().contains("COUNT(g)"));
        assertTrue(mineQuery.countQuery().contains("count(membership)"));
    }

    @Test
    void versionedGroupMemberQuery_isPageableAndHasStableBusinessRoleOrder() throws NoSuchMethodException {
        Method method = com.medicare.backend.features.community.repository.UserGroupMembershipRepository.class
                .getMethod("searchMembersByGroupId", Long.class, String.class, Pageable.class);
        Query query = method.getAnnotation(Query.class);

        assertNotNull(query);
        assertTrue(query.value().contains("join fetch membership.user"));
        assertTrue(query.value().contains("membership.group.id = :groupId"));
        assertTrue(query.value().contains("GroupRole.HOST"));
        assertTrue(query.value().contains("GroupRole.MODERATOR"));
        assertTrue(query.value().contains("membership.joinedAt asc, membership.id asc"));
        assertTrue(query.countQuery().contains("count(membership)"));
        assertFalse(query.countQuery().contains("fetch"));
    }

    @Test
    void versionedArticleCommentQuery_isPageableAndHasFetchSafeCountQuery() throws NoSuchMethodException {
        Method method = ArticleCommentRepository.class.getMethod(
                "findPageByArticleIdOrderByCreatedAtAsc", Long.class, Pageable.class);
        Query query = method.getAnnotation(Query.class);

        assertNotNull(query);
        assertTrue(query.value().contains("join fetch c.author"));
        assertTrue(query.value().contains("join fetch c.article"));
        assertTrue(query.value().contains("order by c.createdAt asc, c.id asc"));
        assertTrue(query.countQuery().contains("count(c)"));
        assertFalse(query.countQuery().contains("fetch"));
        assertTrue(query.countQuery().contains("c.article.id = :articleId"));
    }

    @Test
    void versionedArticleFeedQuery_isPageable() throws NoSuchMethodException {
        Method method = ArticleRepository.class.getMethod(
                "findAllByOrderByCreatedAtDescIdDesc", Pageable.class);
        assertNotNull(method.getAnnotation(org.springframework.data.jpa.repository.EntityGraph.class));
    }

    @Test
    void legacyArticleFeed_remainsExplicitlyBounded() throws NoSuchMethodException {
        Method method = ArticleRepository.class.getMethod("findTop100ByOrderByCreatedAtDescIdDesc");

        assertTrue(java.util.List.class.isAssignableFrom(method.getReturnType()));
        assertNotNull(method.getAnnotation(org.springframework.data.jpa.repository.EntityGraph.class));
    }

    @Test
    void versionedGroupRequestQueries_havePageableCountContracts() throws NoSuchMethodException {
        Method all = GroupCreationRequestRepository.class.getMethod(
                "findPageOrderByCreatedAtDesc", Pageable.class);
        Method mine = GroupCreationRequestRepository.class.getMethod(
                "findPageByRequesterIdOrderByCreatedAtDesc", Long.class, Pageable.class);
        Query allQuery = all.getAnnotation(Query.class);
        Query mineQuery = mine.getAnnotation(Query.class);

        assertNotNull(allQuery);
        assertNotNull(mineQuery);
        assertTrue(allQuery.value().contains("order by request.createdAt desc, request.id desc"));
        assertTrue(allQuery.countQuery().contains("count(request)"));
        assertTrue(mineQuery.value().contains("request.requester.id = :requesterId"));
        assertTrue(mineQuery.countQuery().contains("count(request)"));
    }
}
