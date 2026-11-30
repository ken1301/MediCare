package com.medicare.backend.features.community.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.core.exception.RateLimitExceededException;
import com.medicare.backend.core.ratelimit.RedisAtomicCounter;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.community.entity.Article;
import com.medicare.backend.features.community.entity.ArticleComment;
import com.medicare.backend.features.community.entity.ChatGroup;
import com.medicare.backend.features.community.entity.GroupCreationRequest;
import com.medicare.backend.features.community.entity.GroupPost;
import com.medicare.backend.features.community.entity.GroupPostComment;
import com.medicare.backend.features.community.entity.UserGroupMembership;
import com.medicare.backend.features.community.entity.ReportTicket;
import com.medicare.backend.features.community.dto.response.ChatGroupResponse;
import com.medicare.backend.features.community.enums.GroupCreationRequestStatus;
import com.medicare.backend.features.community.enums.GroupRole;
import com.medicare.backend.features.community.enums.PostStatus;
import com.medicare.backend.features.community.repository.ArticleCommentRepository;
import com.medicare.backend.features.community.repository.ArticleLikeRepository;
import com.medicare.backend.features.community.repository.ArticleRepository;
import com.medicare.backend.features.community.repository.ChatGroupRepository;
import com.medicare.backend.features.community.repository.GroupCreationAuditLogRepository;
import com.medicare.backend.features.community.repository.GroupCreationRequestRepository;
import com.medicare.backend.features.community.repository.GroupGovernanceAuditLogRepository;
import com.medicare.backend.features.community.repository.GroupPostCommentRepository;
import com.medicare.backend.features.community.repository.GroupPostLikeRepository;
import com.medicare.backend.features.community.repository.GroupPostRepository;
import com.medicare.backend.features.community.repository.GroupPostCountProjection;
import com.medicare.backend.features.community.repository.ReportTicketRepository;
import com.medicare.backend.features.community.repository.UserGroupMembershipRepository;
import com.medicare.backend.features.community.dto.request.CreateGroupCreationRequest;
import com.medicare.backend.features.community.dto.request.CreateArticleCommentRequest;
import com.medicare.backend.features.community.dto.request.CreateArticleRequest;
import com.medicare.backend.features.community.dto.request.CreateGroupPostRequest;
import com.medicare.backend.features.community.dto.request.CreateGroupPostCommentRequest;
import com.medicare.backend.features.community.dto.request.ReportPostRequest;
import com.medicare.backend.features.community.dto.response.ArticleResponse;
import com.medicare.backend.features.community.dto.response.GroupMemberResponse;
import com.medicare.backend.features.doctorverification.entity.DoctorVerification;
import com.medicare.backend.features.doctorverification.enums.VerificationStatus;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class CommunityKnowledgeServiceImplTest {

    @Mock private ArticleRepository articleRepository;
    @Mock private ArticleLikeRepository articleLikeRepository;
    @Mock private ArticleCommentRepository articleCommentRepository;
    @Mock private ChatGroupRepository chatGroupRepository;
    @Mock private GroupCreationRequestRepository groupCreationRequestRepository;
    @Mock private GroupCreationAuditLogRepository groupCreationAuditLogRepository;
    @Mock private GroupGovernanceAuditLogRepository groupGovernanceAuditLogRepository;
    @Mock private GroupPostRepository groupPostRepository;
    @Mock private GroupPostLikeRepository groupPostLikeRepository;
    @Mock private GroupPostCommentRepository groupPostCommentRepository;
    @Mock private UserGroupMembershipRepository membershipRepository;
    @Mock private ReportTicketRepository reportTicketRepository;
    @Mock private UserRepository userRepository;
    @Mock private DoctorVerificationRepository doctorVerificationRepository;
    @Mock private DoctorCredentialPolicy doctorCredentialPolicy;
    @Mock private RedisAtomicCounter redisAtomicCounter;
    @Mock private NotificationService notificationService;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @BeforeEach
    void configureCredentialPolicy() {
        lenient().when(doctorCredentialPolicy.isEligibleDoctor(any(User.class))).thenReturn(true);
    }

    @Test
    void deleteGroupPost_allowsModeratorToRemoveApprovedPostFromGroup() {
        CommunityKnowledgeServiceImpl service = service();
        User moderator = user(2L, "moderator@example.com", Role.USER);
        User author = user(3L, "author@example.com", Role.USER);
        ChatGroup group = group(10L);
        GroupPost post = post(99L, group, author);
        SecurityContextHolder.getContext().setAuthentication(
                authenticated(moderator.getEmail())
        );

        when(userRepository.findByEmail(moderator.getEmail())).thenReturn(Optional.of(moderator));
        when(groupPostRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(post));
        when(membershipRepository.findByGroupIdAndUserId(10L, 2L))
                .thenReturn(Optional.of(UserGroupMembership.builder()
                        .group(group)
                        .user(moderator)
                        .groupRole(GroupRole.MODERATOR)
                        .build()));
        when(reportTicketRepository.findAllByReportedPostId(99L)).thenReturn(List.of());

        service.deleteGroupPost(99L);

        verify(groupPostRepository).clearRepliesByPostId(99L);
        verify(groupPostLikeRepository).deleteAllByGroupPostId(99L);
        verify(groupPostCommentRepository).deleteAllByGroupPostId(99L);
        verify(groupPostRepository).delete(post);
    }


    @Test
    void deleteGroupPost_resolvesAndDetachesCommentReportsBeforeDeletingComments() {
        CommunityKnowledgeServiceImpl service = service();
        User moderator = user(2L, "moderator@example.com", Role.USER);
        User author = user(3L, "author@example.com", Role.USER);
        ChatGroup group = group(10L);
        GroupPost post = post(99L, group, author);
        GroupPostComment comment = GroupPostComment.builder()
                .groupPost(post)
                .author(author)
                .content("Reported comment")
                .build();
        comment.setId(50L);
        ReportTicket report = ReportTicket.builder()
                .reportedComment(comment)
                .reporter(moderator)
                .reason("Vi pham")
                .build();
        SecurityContextHolder.getContext().setAuthentication(authenticated(moderator.getEmail()));

        when(userRepository.findByEmail(moderator.getEmail())).thenReturn(Optional.of(moderator));
        when(groupPostRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(post));
        when(membershipRepository.findByGroupIdAndUserId(10L, 2L))
                .thenReturn(Optional.of(UserGroupMembership.builder()
                        .group(group)
                        .user(moderator)
                        .groupRole(GroupRole.MODERATOR)
                        .build()));
        when(reportTicketRepository.findAllByReportedPostId(99L)).thenReturn(List.of());
        when(groupPostCommentRepository.findAllByGroupPostId(99L)).thenReturn(List.of(comment));
        when(reportTicketRepository.findAllByReportedCommentIdIn(List.of(50L))).thenReturn(List.of(report));

        service.deleteGroupPost(99L);

        assertThat(report.getStatus()).isEqualTo(com.medicare.backend.features.community.enums.ReportStatus.RESOLVED);
        assertThat(report.getReportedComment()).isNull();
        verify(reportTicketRepository).save(report);
        verify(reportTicketRepository).findAllByReportedCommentIdIn(List.of(50L));
        verify(reportTicketRepository, never()).findAllByReportedCommentId(anyLong());
        verify(groupPostCommentRepository).deleteAllByGroupPostId(99L);
    }

    @Test
    void deleteGroupPost_rejectsAuthorWhenPendingReportExists() {
        CommunityKnowledgeServiceImpl service = service();
        User author = user(3L, "author@example.com", Role.USER);
        ChatGroup group = group(10L);
        GroupPost post = post(99L, group, author);
        SecurityContextHolder.getContext().setAuthentication(authenticated(author.getEmail()));

        when(userRepository.findByEmail(author.getEmail())).thenReturn(Optional.of(author));
        when(groupPostRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(post));
        when(membershipRepository.existsByGroupIdAndUserId(10L, 3L)).thenReturn(true);
        when(reportTicketRepository.existsByReportedPostIdAndStatus(99L, com.medicare.backend.features.community.enums.ReportStatus.PENDING))
                .thenReturn(true);

        assertThatThrownBy(() -> service.deleteGroupPost(99L))
                .isInstanceOf(BadRequestException.class);
        verify(groupPostRepository, never()).delete(post);
    }

    @Test
    void deleteGroupPost_rejectsNonAuthorNonModerator() {
        CommunityKnowledgeServiceImpl service = service();
        User member = user(4L, "member@example.com", Role.USER);
        User author = user(3L, "author@example.com", Role.USER);
        ChatGroup group = group(10L);
        GroupPost post = post(99L, group, author);
        SecurityContextHolder.getContext().setAuthentication(
                authenticated(member.getEmail())
        );

        when(userRepository.findByEmail(member.getEmail())).thenReturn(Optional.of(member));
        when(groupPostRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(post));
        when(membershipRepository.findByGroupIdAndUserId(10L, 4L))
                .thenReturn(Optional.of(UserGroupMembership.builder()
                        .group(group)
                        .user(member)
                        .groupRole(GroupRole.MEMBER)
                        .build()));

        assertThatThrownBy(() -> service.deleteGroupPost(99L))
                .isInstanceOf(AccessDeniedException.class);
        verify(groupPostRepository, never()).delete(post);
    }

    @Test
    void reportPost_rejectsDuplicatePendingReport() {
        CommunityKnowledgeServiceImpl service = service();
        User reporter = user(2L, "reporter@example.com", Role.USER);
        GroupPost post = post(99L, group(10L), user(3L, "author@example.com", Role.USER));
        post.setStatus(PostStatus.APPROVED);
        SecurityContextHolder.getContext().setAuthentication(authenticated(reporter.getEmail()));

        when(userRepository.findByEmail(reporter.getEmail())).thenReturn(Optional.of(reporter));
        when(groupPostRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(post));
        when(membershipRepository.existsByGroupIdAndUserId(10L, 2L)).thenReturn(true);
        when(reportTicketRepository.existsByReporterIdAndReportedPostIdAndStatus(
                2L, 99L, com.medicare.backend.features.community.enums.ReportStatus.PENDING))
                .thenReturn(true);
        ReportPostRequest request = new ReportPostRequest();
        request.setReason("Nội dung không phù hợp");

        assertThatThrownBy(() -> service.reportPost(99L, request))
                .isInstanceOf(BadRequestException.class);
        verify(reportTicketRepository, never()).save(any());
    }

    @Test
    void reportPost_rejectsUnapprovedPostBeforeSavingReport() {
        CommunityKnowledgeServiceImpl service = service();
        User reporter = user(2L, "reporter@example.com", Role.USER);
        GroupPost post = post(99L, group(10L), user(3L, "author@example.com", Role.USER));
        SecurityContextHolder.getContext().setAuthentication(authenticated(reporter.getEmail()));

        when(userRepository.findByEmail(reporter.getEmail())).thenReturn(Optional.of(reporter));
        when(groupPostRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(post));

        ReportPostRequest request = new ReportPostRequest();
        request.setReason("Nội dung không phù hợp");

        assertThatThrownBy(() -> service.reportPost(99L, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("đã được duyệt");

        verify(reportTicketRepository, never()).save(any());
        verify(membershipRepository, never()).existsByGroupIdAndUserId(anyLong(), anyLong());
    }
    @Test
    void reportComment_createsPendingReportForVisibleApprovedPostComment() {
        CommunityKnowledgeServiceImpl service = service();
        User reporter = user(2L, "reporter@example.com", Role.USER);
        GroupPost post = post(99L, group(10L), user(3L, "author@example.com", Role.USER));
        post.setStatus(PostStatus.APPROVED);
        GroupPostComment comment = GroupPostComment.builder()
                .groupPost(post)
                .author(user(4L, "commenter@example.com", Role.USER))
                .content("unsafe")
                .build();
        comment.setId(77L);
        SecurityContextHolder.getContext().setAuthentication(authenticated(reporter.getEmail()));

        when(userRepository.findByEmail(reporter.getEmail())).thenReturn(Optional.of(reporter));
        when(groupPostCommentRepository.findByIdForUpdate(77L)).thenReturn(Optional.of(comment));
        when(membershipRepository.existsByGroupIdAndUserId(10L, 2L)).thenReturn(true);
        when(reportTicketRepository.existsByReporterIdAndReportedCommentIdAndStatus(
                2L, 77L, com.medicare.backend.features.community.enums.ReportStatus.PENDING))
                .thenReturn(false);
        ReportPostRequest request = new ReportPostRequest();
        request.setReason("Nội dung không phù hợp");

        service.reportComment(77L, request);

        ArgumentCaptor<ReportTicket> captor = ArgumentCaptor.forClass(ReportTicket.class);
        verify(reportTicketRepository).save(captor.capture());
        assertThat(captor.getValue().getReportedComment()).isSameAs(comment);
        assertThat(captor.getValue().getReporter()).isSameAs(reporter);
        assertThat(captor.getValue().getReason()).isEqualTo("Nội dung không phù hợp");
    }

    @Test
    void reportComment_rejectsMissingRequestBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();

        assertThatThrownBy(() -> service.reportComment(77L, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("báo cáo");

        verifyNoInteractions(groupPostCommentRepository, reportTicketRepository, userRepository);
    }

    @Test
    void reports_rejectOversizedReasonBeforeAuthenticationOrRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();
        ReportPostRequest request = new ReportPostRequest();
        request.setReason("x".repeat(501));

        assertThatThrownBy(() -> service.reportPost(99L, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("500");
        assertThatThrownBy(() -> service.reportComment(77L, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("500");

        verifyNoInteractions(
                groupPostRepository,
                groupPostCommentRepository,
                reportTicketRepository,
                userRepository,
                membershipRepository
        );
    }

    @Test
    void updateGroupPost_rejectsSelfReply() {
        CommunityKnowledgeServiceImpl service = service();
        User author = user(3L, "author@example.com", Role.USER);
        ChatGroup group = group(10L);
        GroupPost post = post(99L, group, author);
        post.setStatus(PostStatus.APPROVED);
        SecurityContextHolder.getContext().setAuthentication(authenticated(author.getEmail()));

        when(userRepository.findByEmail(author.getEmail())).thenReturn(Optional.of(author));
        when(groupPostRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(post));
        when(membershipRepository.existsByGroupIdAndUserId(10L, 3L)).thenReturn(true);
        CreateGroupPostRequest request = new CreateGroupPostRequest();
        request.setTitle("Updated title");
        request.setContent("Updated content");
        request.setReplyToPostId(99L);

        assertThatThrownBy(() -> service.updateGroupPost(99L, request))
                .isInstanceOf(BadRequestException.class);
        verify(groupPostRepository, never()).save(any());
    }

    @Test
    void createGroupRequest_rejectsUnverifiedDoctor() {
        CommunityKnowledgeServiceImpl service = service();
        User doctor = user(6L, "doctor@example.com", Role.DOCTOR);
        SecurityContextHolder.getContext().setAuthentication(authenticated(doctor.getEmail()));

        when(userRepository.findByEmail(doctor.getEmail())).thenReturn(Optional.of(doctor));
        when(doctorCredentialPolicy.isEligibleDoctor(doctor)).thenReturn(false);

        assertThatThrownBy(() -> service.createGroupRequest(groupRequestPayload()))
                .isInstanceOf(AccessDeniedException.class);
        verify(groupCreationRequestRepository, never()).save(any());
    }

    @Test
    void createArticle_rejectsMissingRequestBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();

        assertThatThrownBy(() -> service.createArticle(null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("bài viết");

        verifyNoInteractions(articleRepository, userRepository);
    }

    @Test
    void createArticle_rejectsDoctorWhoseCredentialIsNoLongerEligible() {
        CommunityKnowledgeServiceImpl service = service();
        User doctor = user(6L, "doctor@example.com", Role.DOCTOR);
        CreateArticleRequest request = new CreateArticleRequest();
        request.setTitle("Health article");
        request.setContent("Article content");
        SecurityContextHolder.getContext().setAuthentication(authenticated(doctor.getEmail()));
        when(userRepository.findByEmail(doctor.getEmail())).thenReturn(Optional.of(doctor));
        when(doctorCredentialPolicy.isEligibleDoctor(doctor)).thenReturn(false);

        assertThatThrownBy(() -> service.createArticle(request))
                .isInstanceOf(AccessDeniedException.class);

        verify(articleRepository, never()).save(any());
    }

    @Test
    void createArticle_rejectsMissingTitleOrContentBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();
        CreateArticleRequest request = new CreateArticleRequest();
        request.setTitle(" ");
        request.setContent(null);

        assertThatThrownBy(() -> service.createArticle(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Tiêu đề");

        request.setTitle("Valid title");
        assertThatThrownBy(() -> service.createArticle(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Nội dung");

        verifyNoInteractions(articleRepository, userRepository);
    }

    @Test
    void createArticle_rejectsOversizedFieldsBeforeAuthenticationOrPersistence() {
        CommunityKnowledgeServiceImpl service = service();
        CreateArticleRequest request = new CreateArticleRequest();
        request.setTitle("t".repeat(201));
        request.setContent("valid");

        assertThatThrownBy(() -> service.createArticle(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Tiêu đề bài viết");

        request.setTitle("valid");
        request.setContent("c".repeat(20001));
        assertThatThrownBy(() -> service.createArticle(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Nội dung bài viết");

        request.setContent("valid");
        request.setTags("x".repeat(501));
        assertThatThrownBy(() -> service.createArticle(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Thẻ");

        request.setTags(null);
        request.setImageUrl("x".repeat(1001));
        assertThatThrownBy(() -> service.createArticle(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Đường dẫn ảnh");

        verifyNoInteractions(articleRepository, userRepository);
    }

    @Test
    void createArticleComment_rejectsMissingRequestBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();

        assertThatThrownBy(() -> service.createArticleComment(10L, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("bình luận");

        verifyNoInteractions(articleRepository, articleCommentRepository, userRepository);
    }

    @Test
    void createArticleComment_rejectsMissingContentBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();
        CreateArticleCommentRequest request = new CreateArticleCommentRequest();
        request.setContent(" ");

        assertThatThrownBy(() -> service.createArticleComment(10L, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Nội dung");

        verifyNoInteractions(articleRepository, articleCommentRepository, userRepository);
    }

    @Test
    void createArticleComment_rejectsOversizedContentBeforeAuthenticationOrPersistence() {
        CommunityKnowledgeServiceImpl service = service();
        CreateArticleCommentRequest request = new CreateArticleCommentRequest();
        request.setContent("c".repeat(2001));

        assertThatThrownBy(() -> service.createArticleComment(10L, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Nội dung bình luận");

        verifyNoInteractions(articleRepository, articleCommentRepository, userRepository);
    }

    @Test
    void createGroupRequest_rejectsMissingRequestBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();

        assertThatThrownBy(() -> service.createGroupRequest(null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("tạo nhóm");

        verifyNoInteractions(groupCreationRequestRepository, userRepository);
    }

    @Test
    void createGroupRequest_rejectsOversizedBoundedFieldsBeforeAuthenticationOrPersistence() {
        CommunityKnowledgeServiceImpl service = service();
        CreateGroupCreationRequest oversizedName = groupRequestPayload();
        oversizedName.setName("n".repeat(121));
        assertThatThrownBy(() -> service.createGroupRequest(oversizedName))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Tên nhóm");

        CreateGroupCreationRequest oversizedShortDescription = groupRequestPayload();
        oversizedShortDescription.setShortDescription("s".repeat(256));
        assertThatThrownBy(() -> service.createGroupRequest(oversizedShortDescription))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Mô tả ngắn");

        CreateGroupCreationRequest oversizedCategory = groupRequestPayload();
        oversizedCategory.setCategory("c".repeat(81));
        assertThatThrownBy(() -> service.createGroupRequest(oversizedCategory))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Chuyên khoa");

        CreateGroupCreationRequest oversizedCoverImageUrl = groupRequestPayload();
        oversizedCoverImageUrl.setCoverImageUrl("x".repeat(1001));
        assertThatThrownBy(() -> service.createGroupRequest(oversizedCoverImageUrl))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Đường dẫn ảnh bìa");

        CreateGroupCreationRequest oversizedGroupType = groupRequestPayload();
        oversizedGroupType.setGroupType("g".repeat(41));
        assertThatThrownBy(() -> service.createGroupRequest(oversizedGroupType))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Loại nhóm");

        CreateGroupCreationRequest oversizedModerationIntent = groupRequestPayload();
        oversizedModerationIntent.setModerationIntent("m".repeat(121));
        assertThatThrownBy(() -> service.createGroupRequest(oversizedModerationIntent))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Mục đích kiểm duyệt");

        verifyNoInteractions(userRepository, groupCreationRequestRepository, chatGroupRepository);
    }

    @Test
    void getMyGroupRequests_returnsRequesterHistory() {
        CommunityKnowledgeServiceImpl service = service();
        User doctor = user(6L, "doctor@example.com", Role.DOCTOR);
        GroupCreationRequest request = GroupCreationRequest.builder()
                .requester(doctor)
                .groupType("SPECIALTY_PUBLIC")
                .name("Cong dong Nhi")
                .shortDescription("Mo ta")
                .detailedPurpose("Muc dich")
                .category("Nhi khoa")
                .status(GroupCreationRequestStatus.PENDING)
                .build();
        request.setId(15L);

        SecurityContextHolder.getContext().setAuthentication(authenticated(doctor.getEmail()));
        when(userRepository.findByEmail(doctor.getEmail())).thenReturn(Optional.of(doctor));
        when(groupCreationRequestRepository.findTop100ByRequesterIdOrderByCreatedAtDescIdDesc(6L)).thenReturn(List.of(request));

        assertThat(service.getMyGroupRequests())
                .hasSize(1)
                .first()
                .extracting("id", "name", "status")
                .containsExactly(15L, "Cong dong Nhi", GroupCreationRequestStatus.PENDING.name());
    }

    @Test
    void getAdminGroupRequestsPage_enforcesAdminAndMapsPage() {
        CommunityKnowledgeServiceImpl service = service();
        User admin = user(1L, "admin@example.com", Role.ADMIN);
        GroupCreationRequest request = GroupCreationRequest.builder()
                .requester(user(6L, "doctor@example.com", Role.DOCTOR))
                .groupType("SPECIALTY_PUBLIC")
                .name("Admin page group")
                .shortDescription("Short")
                .detailedPurpose("Purpose")
                .category("Nhi khoa")
                .status(GroupCreationRequestStatus.PENDING)
                .build();
        request.setId(21L);
        PageRequest pageable = PageRequest.of(0, 10);

        SecurityContextHolder.getContext().setAuthentication(authenticated(admin.getEmail()));
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(groupCreationRequestRepository.findPageOrderByCreatedAtDesc(pageable))
                .thenReturn(new PageImpl<>(List.of(request), pageable, 1));

        var response = service.getAdminGroupRequestsPage(pageable, null);

        assertThat(response.getContent()).hasSize(1);
        assertThat(response.getContent().get(0).getName()).isEqualTo("Admin page group");
        assertThat(response.getTotalElements()).isEqualTo(1);
        verify(groupCreationRequestRepository).findPageOrderByCreatedAtDesc(pageable);
    }

    @Test
    void approveGroupRequest_createsActiveGroupAndHostMembership() {
        CommunityKnowledgeServiceImpl service = service();
        User admin = user(1L, "admin@example.com", Role.ADMIN);
        User doctor = user(6L, "doctor@example.com", Role.DOCTOR);
        GroupCreationRequest request = GroupCreationRequest.builder()
                .requester(doctor)
                .groupType("DOCTOR_CLINIC")
                .name("Phong kham Nhi")
                .shortDescription("Tu van Nhi khoa")
                .detailedPurpose("Dong hanh cha me")
                .category("Nhi khoa")
                .status(GroupCreationRequestStatus.PENDING)
                .build();
        request.setId(11L);
        ChatGroup savedGroup = ChatGroup.builder()
                .name("Phong kham Nhi")
                .isPrivate(true)
                .leadDoctor(doctor)
                .build();
        savedGroup.setId(100L);

        SecurityContextHolder.getContext().setAuthentication(authenticated(admin.getEmail()));
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(groupCreationRequestRepository.findById(11L)).thenReturn(Optional.of(request));
        when(chatGroupRepository.existsByNameIgnoreCase("Phong kham Nhi")).thenReturn(false);
        when(chatGroupRepository.findByLeadDoctorIdAndIsPrivateTrue(6L)).thenReturn(Optional.empty());
        when(chatGroupRepository.save(any(ChatGroup.class))).thenReturn(savedGroup);
        when(membershipRepository.findByGroupIdAndUserId(100L, 6L)).thenReturn(Optional.empty());
        when(groupCreationRequestRepository.save(any(GroupCreationRequest.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.approveGroupRequest(11L);

        assertThat(request.getStatus()).isEqualTo(GroupCreationRequestStatus.APPROVED);
        assertThat(request.getReviewer()).isEqualTo(admin);
        verify(chatGroupRepository).save(any(ChatGroup.class));
        verify(membershipRepository).save(any(UserGroupMembership.class));
        verify(groupCreationAuditLogRepository).save(any());
    }

    @Test
    void host_canPromoteMemberToModerator() {
        CommunityKnowledgeServiceImpl service = service();
        User host = user(2L, "host@example.com", Role.USER);
        User member = user(3L, "member@example.com", Role.USER);
        ChatGroup group = group(10L);
        UserGroupMembership membership = UserGroupMembership.builder()
                .group(group)
                .user(member)
                .groupRole(GroupRole.MEMBER)
                .build();

        SecurityContextHolder.getContext().setAuthentication(authenticated(host.getEmail()));
        when(userRepository.findByEmail(host.getEmail())).thenReturn(Optional.of(host));
        when(chatGroupRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(membershipRepository.existsByGroupIdAndUserIdAndGroupRole(10L, 2L, GroupRole.HOST)).thenReturn(true);
        when(membershipRepository.findByGroupIdAndUserId(10L, 3L)).thenReturn(Optional.of(membership));
        when(membershipRepository.save(any(UserGroupMembership.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var request = new com.medicare.backend.features.community.dto.request.UpdateGroupMemberRoleRequest();
        request.setRole("MODERATOR");
        request.setReason("Promote member to moderator");

        assertThat(service.updateGroupMemberRole(10L, 3L, request).getRole()).isEqualTo(GroupRole.MODERATOR);
        verify(groupGovernanceAuditLogRepository).save(any());
    }

    @Test
    void admin_cannotDemoteLastHost() {
        CommunityKnowledgeServiceImpl service = service();
        User admin = user(1L, "admin@example.com", Role.ADMIN);
        User host = user(2L, "host@example.com", Role.USER);
        ChatGroup group = group(10L);
        UserGroupMembership membership = UserGroupMembership.builder()
                .group(group)
                .user(host)
                .groupRole(GroupRole.HOST)
                .build();

        SecurityContextHolder.getContext().setAuthentication(authenticated(admin.getEmail()));
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(chatGroupRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(membershipRepository.findByGroupIdAndUserId(10L, 2L)).thenReturn(Optional.of(membership));
        when(membershipRepository.countByGroupIdAndGroupRole(10L, GroupRole.HOST)).thenReturn(1L);

        var request = new com.medicare.backend.features.community.dto.request.UpdateGroupMemberRoleRequest();
        request.setRole("MEMBER");
        request.setReason("Demote host to member");

        assertThatThrownBy(() -> service.updateGroupMemberRole(10L, 2L, request))
                .isInstanceOf(com.medicare.backend.core.exception.BadRequestException.class);
    }

    @Test
    void joinChatGroup_usesLockedGroupBeforeMembershipMutation() {
        CommunityKnowledgeServiceImpl service = service();
        User member = user(3L, "member@example.com", Role.USER);
        ChatGroup group = group(10L);
        SecurityContextHolder.getContext().setAuthentication(authenticated(member.getEmail()));
        when(userRepository.findByEmail(member.getEmail())).thenReturn(Optional.of(member));
        when(chatGroupRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(membershipRepository.findByGroupIdAndUserId(10L, 3L)).thenReturn(Optional.empty());
        when(membershipRepository.save(any(UserGroupMembership.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(membershipRepository.countByGroupId(10L)).thenReturn(1L);

        service.joinChatGroup(10L);

        verify(chatGroupRepository).findByIdForUpdate(10L);
        verify(membershipRepository).save(any(UserGroupMembership.class));
    }

    @Test
    void leaveChatGroup_rejectsSystemAdminWhenSoleHost() {
        CommunityKnowledgeServiceImpl service = service();
        User adminHost = user(1L, "admin@example.com", Role.ADMIN);
        ChatGroup group = group(10L);
        UserGroupMembership membership = UserGroupMembership.builder()
                .group(group)
                .user(adminHost)
                .groupRole(GroupRole.HOST)
                .build();

        SecurityContextHolder.getContext().setAuthentication(authenticated(adminHost.getEmail()));
        when(userRepository.findByEmail(adminHost.getEmail())).thenReturn(Optional.of(adminHost));
        when(chatGroupRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(membershipRepository.findByGroupIdAndUserId(10L, 1L)).thenReturn(Optional.of(membership));
        when(membershipRepository.countByGroupIdAndGroupRole(10L, GroupRole.HOST)).thenReturn(1L);

        assertThatThrownBy(() -> service.leaveChatGroup(10L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Nhom phai luon co it nhat mot host");

        verify(membershipRepository, never()).delete(any());
    }

    @Test
    void leaveChatGroup_allowsSystemAdminWhenAnotherHostExists() {
        CommunityKnowledgeServiceImpl service = service();
        User adminHost = user(1L, "admin@example.com", Role.ADMIN);
        ChatGroup group = group(10L);
        UserGroupMembership membership = UserGroupMembership.builder()
                .group(group)
                .user(adminHost)
                .groupRole(GroupRole.HOST)
                .build();

        SecurityContextHolder.getContext().setAuthentication(authenticated(adminHost.getEmail()));
        when(userRepository.findByEmail(adminHost.getEmail())).thenReturn(Optional.of(adminHost));
        when(chatGroupRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(membershipRepository.findByGroupIdAndUserId(10L, 1L)).thenReturn(Optional.of(membership));
        when(membershipRepository.countByGroupIdAndGroupRole(10L, GroupRole.HOST)).thenReturn(2L);

        service.leaveChatGroup(10L);

        verify(membershipRepository).delete(membership);
    }

    @Test
    void leaveChatGroup_rejectsNonAdminHost() {
        CommunityKnowledgeServiceImpl service = service();
        User host = user(2L, "host@example.com", Role.USER);
        ChatGroup group = group(10L);
        UserGroupMembership membership = UserGroupMembership.builder()
                .group(group)
                .user(host)
                .groupRole(GroupRole.HOST)
                .build();

        SecurityContextHolder.getContext().setAuthentication(authenticated(host.getEmail()));
        when(userRepository.findByEmail(host.getEmail())).thenReturn(Optional.of(host));
        when(chatGroupRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(membershipRepository.findByGroupIdAndUserId(10L, 2L)).thenReturn(Optional.of(membership));
        when(membershipRepository.countByGroupIdAndGroupRole(10L, GroupRole.HOST)).thenReturn(2L);

        assertThatThrownBy(() -> service.leaveChatGroup(10L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Host không thể rời phòng tư vấn đang quản lý");

        verify(membershipRepository, never()).delete(any());
    }

    @Test
    void leaveChatGroup_allowsRegularMemberToLeave() {
        CommunityKnowledgeServiceImpl service = service();
        User member = user(3L, "member@example.com", Role.USER);
        ChatGroup group = group(10L);
        UserGroupMembership membership = UserGroupMembership.builder()
                .group(group)
                .user(member)
                .groupRole(GroupRole.MEMBER)
                .build();

        SecurityContextHolder.getContext().setAuthentication(authenticated(member.getEmail()));
        when(userRepository.findByEmail(member.getEmail())).thenReturn(Optional.of(member));
        when(chatGroupRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(membershipRepository.findByGroupIdAndUserId(10L, 3L)).thenReturn(Optional.of(membership));

        service.leaveChatGroup(10L);

        verify(membershipRepository).delete(membership);
    }

    @Test
    void freezeGroup_marksGroupFrozenAndStoresAudit() {
        CommunityKnowledgeServiceImpl service = service();
        User admin = user(1L, "admin@example.com", Role.ADMIN);
        ChatGroup group = group(10L);

        SecurityContextHolder.getContext().setAuthentication(authenticated(admin.getEmail()));
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(chatGroupRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(chatGroupRepository.save(any(ChatGroup.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.freezeGroup(10L, "Suspicious activity");

        assertThat(group.isFrozen()).isTrue();
        verify(groupGovernanceAuditLogRepository).save(any());
    }

    @Test
    void rejectGroupRequest_requiresPendingRequestAndStoresReason() {
        CommunityKnowledgeServiceImpl service = service();
        User admin = user(1L, "admin@example.com", Role.ADMIN);
        User doctor = user(6L, "doctor@example.com", Role.DOCTOR);
        GroupCreationRequest request = GroupCreationRequest.builder()
                .requester(doctor)
                .groupType("SPECIALTY_PUBLIC")
                .name("Cong dong Nhi")
                .shortDescription("Mo ta")
                .detailedPurpose("Muc dich")
                .category("Nhi khoa")
                .status(GroupCreationRequestStatus.PENDING)
                .build();
        request.setId(12L);

        SecurityContextHolder.getContext().setAuthentication(authenticated(admin.getEmail()));
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(groupCreationRequestRepository.findById(12L)).thenReturn(Optional.of(request));
        when(groupCreationRequestRepository.save(any(GroupCreationRequest.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.rejectGroupRequest(12L, "Khong phu hop");

        assertThat(request.getStatus()).isEqualTo(GroupCreationRequestStatus.REJECTED);
        assertThat(request.getRejectionReason()).isEqualTo("Khong phu hop");
        assertThat(request.getReviewer()).isEqualTo(admin);
        verify(groupCreationAuditLogRepository).save(any());
    }

    @Test
    void createGroupPost_allowsPostingWhenSlowModeCountIsOne() {
        CommunityKnowledgeServiceImpl service = service();
        User user = user(2L, "user@example.com", Role.USER);
        ChatGroup group = group(10L);
        SecurityContextHolder.getContext().setAuthentication(authenticated(user.getEmail()));

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(chatGroupRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(membershipRepository.existsByGroupIdAndUserId(10L, 2L)).thenReturn(true);
        when(redisAtomicCounter.increment("community:slowmode:group:10:user:2", Duration.ofSeconds(5))).thenReturn(1L);
        when(groupPostRepository.save(any(GroupPost.class))).thenAnswer(invocation -> {
            GroupPost saved = invocation.getArgument(0);
            saved.setId(100L);
            return saved;
        });

        CreateGroupPostRequest request = new CreateGroupPostRequest();
        request.setTitle("Post Title");
        request.setContent("Post Content");

        var response = service.createGroupPost(10L, request);

        assertThat(response).isNotNull();
        assertThat(response.getTitle()).isEqualTo("Post Title");
        verify(redisAtomicCounter).increment("community:slowmode:group:10:user:2", Duration.ofSeconds(5));
    }

    @Test
    void createGroupPost_rejectsMissingRequestBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();

        assertThatThrownBy(() -> service.createGroupPost(10L, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("bài viết");

        verifyNoInteractions(chatGroupRepository, groupPostRepository, membershipRepository);
    }

    @Test
    void createGroupPost_rejectsOversizedFieldsBeforeAuthenticationOrPersistence() {
        CommunityKnowledgeServiceImpl service = service();
        CreateGroupPostRequest request = new CreateGroupPostRequest();
        request.setTitle("t".repeat(501));
        request.setContent("valid");

        assertThatThrownBy(() -> service.createGroupPost(10L, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Tiêu đề");

        request.setTitle("valid");
        request.setContent("c".repeat(4001));
        assertThatThrownBy(() -> service.createGroupPost(10L, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Nội dung");

        request.setContent("valid");
        request.setTags("x".repeat(501));
        assertThatThrownBy(() -> service.createGroupPost(10L, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Tags");

        request.setTags(null);
        request.setImageUrl("x".repeat(1001));
        assertThatThrownBy(() -> service.createGroupPost(10L, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Đường dẫn ảnh");

        verifyNoInteractions(userRepository, chatGroupRepository, groupPostRepository, membershipRepository);
    }

    @Test
    void updateGroupPost_rejectsMissingRequestBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();

        assertThatThrownBy(() -> service.updateGroupPost(99L, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("bài viết");

        verifyNoInteractions(groupPostRepository, membershipRepository);
    }

    @Test
    void createGroupPostComment_rejectsMissingRequestBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();

        assertThatThrownBy(() -> service.createGroupPostComment(99L, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("bình luận");

        verifyNoInteractions(groupPostRepository, groupPostCommentRepository, membershipRepository);
    }

    @Test
    void createGroupPostComment_rejectsOversizedContentBeforeAuthenticationOrPersistence() {
        CommunityKnowledgeServiceImpl service = service();
        CreateGroupPostCommentRequest request = new CreateGroupPostCommentRequest();
        request.setContent("c".repeat(2001));

        assertThatThrownBy(() -> service.createGroupPostComment(99L, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("bình luận");

        verifyNoInteractions(userRepository, groupPostRepository, groupPostCommentRepository, membershipRepository);
    }

    @Test
    void updateGroupMemberRole_rejectsMissingRequestBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();

        assertThatThrownBy(() -> service.updateGroupMemberRole(10L, 2L, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("vai trò");

        verifyNoInteractions(chatGroupRepository, membershipRepository);
    }

    @Test
    void approveGroupPost_rejectsNonPositiveIdBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();

        assertThatThrownBy(() -> service.approveGroupPost(0L))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(groupPostRepository, userRepository);
    }

    @Test
    void deleteGroupPost_rejectsNonPositiveIdBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();

        assertThatThrownBy(() -> service.deleteGroupPost(-1L))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(groupPostRepository, userRepository);
    }

    @Test
    void reportComment_rejectsNonPositiveIdBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();

        assertThatThrownBy(() -> service.reportComment(0L, new ReportPostRequest()))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(groupPostCommentRepository, userRepository);
    }

    @Test
    void toggleGroupPostLike_rejectsNonPositiveIdBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();

        assertThatThrownBy(() -> service.toggleGroupPostLike(0L))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(groupPostRepository, userRepository);
    }

    @Test
    void getGroupPostComments_rejectsNonPositiveIdBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();

        assertThatThrownBy(() -> service.getGroupPostComments(0L, PageRequest.of(0, 10)))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(groupPostRepository, userRepository);
    }

    @Test
    void createGroupPostComment_rejectsNonPositiveIdBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();
        CreateGroupPostCommentRequest request = new CreateGroupPostCommentRequest();
        request.setContent("comment");

        assertThatThrownBy(() -> service.createGroupPostComment(0L, request))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(groupPostRepository, groupPostCommentRepository, userRepository);
    }

    @Test
    void toggleArticleLike_rejectsNonPositiveIdBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();

        assertThatThrownBy(() -> service.toggleArticleLike(0L))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(articleRepository, userRepository);
    }

    @Test
    void getArticleComments_rejectsNonPositiveIdBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();

        assertThatThrownBy(() -> service.getArticleComments(-1L))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(articleRepository, articleCommentRepository);
    }

    @Test
    void getArticleComments_usesBoundedLegacyRead() {
        CommunityKnowledgeServiceImpl service = service();
        Article article = Article.builder()
                .title("Article")
                .content("Content")
                .author(user(3L, "author@example.com", Role.USER))
                .build();
        article.setId(20L);
        when(articleRepository.existsById(20L)).thenReturn(true);
        when(articleCommentRepository.findTop100ByArticleIdOrderByCreatedAtAscIdAsc(20L))
                .thenReturn(List.of());

        assertThat(service.getArticleComments(20L)).isEmpty();

        verify(articleCommentRepository).findTop100ByArticleIdOrderByCreatedAtAscIdAsc(20L);
        verify(articleCommentRepository, never()).findAllByArticleIdOrderByCreatedAtAsc(20L);
    }

    @Test
    void getArticleCommentsPage_preservesArticleBoundaryAndMapsPagedComments() {
        CommunityKnowledgeServiceImpl service = service();
        User author = user(3L, "comment-author@example.com", Role.USER);
        Article article = Article.builder()
                .title("Article")
                .content("Content")
                .author(author)
                .build();
        article.setId(20L);
        ArticleComment comment = ArticleComment.builder()
                .article(article)
                .author(author)
                .content("A comment")
                .build();
        comment.setId(30L);
        PageRequest pageable = PageRequest.of(0, 10);

        when(articleRepository.existsById(20L)).thenReturn(true);
        when(articleCommentRepository.findPageByArticleIdOrderByCreatedAtAsc(20L, pageable))
                .thenReturn(new PageImpl<>(List.of(comment), pageable, 1));

        var response = service.getArticleCommentsPage(20L, pageable);

        assertThat(response.getContent()).hasSize(1);
        assertThat(response.getContent().get(0).getArticleId()).isEqualTo(20L);
        assertThat(response.getContent().get(0).getAuthorId()).isEqualTo(3L);
        assertThat(response.getTotalElements()).isEqualTo(1);
        verify(articleRepository).existsById(20L);
        verify(articleCommentRepository).findPageByArticleIdOrderByCreatedAtAsc(20L, pageable);
    }

    @Test
    void createArticleComment_rejectsNonPositiveIdBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();
        CreateArticleCommentRequest request = new CreateArticleCommentRequest();
        request.setContent("comment");

        assertThatThrownBy(() -> service.createArticleComment(0L, request))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(articleRepository, articleCommentRepository, userRepository);
    }

    @Test
    void approveGroupRequest_rejectsNonPositiveIdBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();

        assertThatThrownBy(() -> service.approveGroupRequest(0L))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(groupCreationRequestRepository, userRepository);
    }

    @Test
    void rejectGroupRequest_rejectsNonPositiveIdBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();

        assertThatThrownBy(() -> service.rejectGroupRequest(-1L, "reason"))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(groupCreationRequestRepository, userRepository);
    }

    @Test
    void updateGroupMemberRole_rejectsNonPositiveTargetIdBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();
        var request = new com.medicare.backend.features.community.dto.request.UpdateGroupMemberRoleRequest();
        request.setRole("MEMBER");
        request.setReason("valid reason");

        assertThatThrownBy(() -> service.updateGroupMemberRole(10L, 0L, request))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(chatGroupRepository, membershipRepository, userRepository);
    }

    @Test
    void kickMember_rejectsNonPositiveTargetIdBeforeRepositoryAccess() {
        CommunityKnowledgeServiceImpl service = service();

        assertThatThrownBy(() -> service.kickMember(10L, 0L, "reason"))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(chatGroupRepository, membershipRepository, userRepository);
    }

    @Test
    void updateGroupPost_blocksModerationQueueFloodingInSlowMode() {
        CommunityKnowledgeServiceImpl service = service();
        User user = user(2L, "user@example.com", Role.USER);
        ChatGroup group = group(10L);
        GroupPost post = post(99L, group, user);
        post.setStatus(PostStatus.APPROVED);
        SecurityContextHolder.getContext().setAuthentication(authenticated(user.getEmail()));

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(groupPostRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(post));
        when(membershipRepository.existsByGroupIdAndUserId(10L, 2L)).thenReturn(true);
        when(redisAtomicCounter.increment("community:slowmode:group:10:user:2", Duration.ofSeconds(5)))
                .thenReturn(2L);

        CreateGroupPostRequest request = new CreateGroupPostRequest();
        request.setTitle("Updated title");
        request.setContent("Updated content");

        assertThatThrownBy(() -> service.updateGroupPost(99L, request))
                .isInstanceOf(RateLimitExceededException.class);
        verify(groupPostRepository, never()).save(any());
    }

    @Test
    void createGroupPostComment_blocksCommentSpamInSlowMode() {
        CommunityKnowledgeServiceImpl service = service();
        User user = user(2L, "user@example.com", Role.USER);
        ChatGroup group = group(10L);
        GroupPost post = post(99L, group, user(3L, "author@example.com", Role.USER));
        post.setStatus(PostStatus.APPROVED);
        SecurityContextHolder.getContext().setAuthentication(authenticated(user.getEmail()));

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(chatGroupRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(groupPostRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(post));
        when(membershipRepository.existsByGroupIdAndUserId(10L, 2L)).thenReturn(true);
        when(redisAtomicCounter.increment("community:slowmode:group:10:user:2", Duration.ofSeconds(5)))
                .thenReturn(2L);

        CreateGroupPostCommentRequest request = new CreateGroupPostCommentRequest();
        request.setContent("Spam comment");

        assertThatThrownBy(() -> service.createGroupPostComment(99L, request))
                .isInstanceOf(RateLimitExceededException.class);
        verify(groupPostCommentRepository, never()).save(any());
    }
    @Test
    void createGroupPost_blocksPostingWhenSlowModeCountGreaterThanOne() {
        CommunityKnowledgeServiceImpl service = service();
        User user = user(2L, "user@example.com", Role.USER);
        ChatGroup group = group(10L);
        SecurityContextHolder.getContext().setAuthentication(authenticated(user.getEmail()));

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(chatGroupRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(membershipRepository.existsByGroupIdAndUserId(10L, 2L)).thenReturn(true);
        when(redisAtomicCounter.increment("community:slowmode:group:10:user:2", Duration.ofSeconds(5))).thenReturn(2L);

        CreateGroupPostRequest request = new CreateGroupPostRequest();
        request.setTitle("Post Title");
        request.setContent("Post Content");

        assertThatThrownBy(() -> service.createGroupPost(10L, request))
                .isInstanceOf(RateLimitExceededException.class)
                .hasMessageContaining("Vui lòng đợi 5 giây");
        verify(groupPostRepository, never()).save(any());
    }

    @Test
    void createGroupPost_bypassesSlowModeForDoctorAndAdmin() {
        CommunityKnowledgeServiceImpl service = service();
        User doctor = user(6L, "doctor@example.com", Role.DOCTOR);
        ChatGroup group = group(10L);
        SecurityContextHolder.getContext().setAuthentication(authenticated(doctor.getEmail()));

        when(userRepository.findByEmail(doctor.getEmail())).thenReturn(Optional.of(doctor));
        when(chatGroupRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(membershipRepository.existsByGroupIdAndUserId(10L, 6L)).thenReturn(true);
        when(groupPostRepository.save(any(GroupPost.class))).thenAnswer(invocation -> {
            GroupPost saved = invocation.getArgument(0);
            saved.setId(101L);
            return saved;
        });

        CreateGroupPostRequest request = new CreateGroupPostRequest();
        request.setTitle("Doctor Post");
        request.setContent("Medical advice");

        var response = service.createGroupPost(10L, request);

        assertThat(response).isNotNull();
        verify(redisAtomicCounter, never()).increment(any(), any());
    }

    @Test
    void approveGroupPost_rejectsAlreadyProcessedPost() {
        CommunityKnowledgeServiceImpl service = service();
        User moderator = user(2L, "moderator@example.com", Role.USER);
        GroupPost post = post(99L, group(10L), user(3L, "author@example.com", Role.USER));
        post.setStatus(PostStatus.APPROVED);
        SecurityContextHolder.getContext().setAuthentication(authenticated(moderator.getEmail()));

        when(userRepository.findByEmail(moderator.getEmail())).thenReturn(Optional.of(moderator));
        when(groupPostRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(post));
        when(membershipRepository.findByGroupIdAndUserId(10L, 2L))
                .thenReturn(Optional.of(UserGroupMembership.builder()
                        .group(post.getChatGroup())
                        .user(moderator)
                        .groupRole(GroupRole.MODERATOR)
                        .build()));

        assertThatThrownBy(() -> service.approveGroupPost(99L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("chờ duyệt");
        verify(groupPostRepository, never()).save(any());
        verify(notificationService, never()).createNotificationForUser(any(), any(), any(), any(), any(), any());
    }

    @Test
    void approveGroupPost_clearsPreviousRejectionReason() {
        CommunityKnowledgeServiceImpl service = service();
        User moderator = user(2L, "moderator@example.com", Role.USER);
        GroupPost post = post(99L, group(10L), user(3L, "author@example.com", Role.USER));
        post.setRejectionReason("previous reason");
        SecurityContextHolder.getContext().setAuthentication(authenticated(moderator.getEmail()));

        when(userRepository.findByEmail(moderator.getEmail())).thenReturn(Optional.of(moderator));
        when(groupPostRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(post));
        when(membershipRepository.findByGroupIdAndUserId(10L, 2L))
                .thenReturn(Optional.of(UserGroupMembership.builder()
                        .group(post.getChatGroup())
                        .user(moderator)
                        .groupRole(GroupRole.MODERATOR)
                        .build()));

        service.approveGroupPost(99L);

        assertThat(post.getStatus()).isEqualTo(PostStatus.APPROVED);
        assertThat(post.getRejectionReason()).isNull();
    }

    @Test
    void rejectGroupPost_rejectsAlreadyProcessedPost() {
        CommunityKnowledgeServiceImpl service = service();
        User moderator = user(2L, "moderator@example.com", Role.USER);
        GroupPost post = post(99L, group(10L), user(3L, "author@example.com", Role.USER));
        post.setStatus(PostStatus.REJECTED);
        SecurityContextHolder.getContext().setAuthentication(authenticated(moderator.getEmail()));

        when(userRepository.findByEmail(moderator.getEmail())).thenReturn(Optional.of(moderator));
        when(groupPostRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(post));
        when(membershipRepository.findByGroupIdAndUserId(10L, 2L))
                .thenReturn(Optional.of(UserGroupMembership.builder()
                        .group(post.getChatGroup())
                        .user(moderator)
                        .groupRole(GroupRole.MODERATOR)
                        .build()));

        assertThatThrownBy(() -> service.rejectGroupPost(99L, "reason"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("chờ duyệt");
        verify(groupPostRepository, never()).save(any());
        verify(notificationService, never()).createNotificationForUser(any(), any(), any(), any(), any(), any());
    }

    @Test
    void reportPost_rejectsMissingReasonWithoutServerError() {
        CommunityKnowledgeServiceImpl service = service();

        assertThatThrownBy(() -> service.reportPost(99L, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("báo cáo");

        verifyNoInteractions(groupPostRepository, reportTicketRepository, userRepository);
    }
    @Test
    void approveGroupPost_sendsNotificationToAuthor() {
        CommunityKnowledgeServiceImpl service = service();
        User moderator = user(2L, "moderator@example.com", Role.USER);
        User author = user(3L, "author@example.com", Role.USER);
        ChatGroup group = group(10L);
        GroupPost post = post(99L, group, author);

        SecurityContextHolder.getContext().setAuthentication(authenticated(moderator.getEmail()));

        when(userRepository.findByEmail(moderator.getEmail())).thenReturn(Optional.of(moderator));
        when(groupPostRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(post));
        when(membershipRepository.findByGroupIdAndUserId(10L, 2L))
                .thenReturn(Optional.of(UserGroupMembership.builder()
                        .group(group)
                        .user(moderator)
                        .groupRole(GroupRole.MODERATOR)
                        .build()));

        service.approveGroupPost(99L);

        assertThat(post.getStatus()).isEqualTo(PostStatus.APPROVED);
        assertThat(post.getReviewer()).isEqualTo(moderator);
        verify(groupPostRepository).save(post);
        verify(notificationService).createNotificationForUser(
                author,
                "Bài viết đã được phê duyệt",
                "Bài viết của bạn trong nhóm đã được phê duyệt",
                NotificationType.SYSTEM,
                "GROUP_POST",
                10L
        );
    }

    @Test
    void rejectGroupPost_sendsNotificationToAuthorWithReason() {
        CommunityKnowledgeServiceImpl service = service();
        User moderator = user(2L, "moderator@example.com", Role.USER);
        User author = user(3L, "author@example.com", Role.USER);
        ChatGroup group = group(10L);
        GroupPost post = post(99L, group, author);
        String reason = "  Nội dung không phù hợp quy định  ";
        String normalizedReason = reason.trim();

        SecurityContextHolder.getContext().setAuthentication(authenticated(moderator.getEmail()));

        when(userRepository.findByEmail(moderator.getEmail())).thenReturn(Optional.of(moderator));
        when(groupPostRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(post));
        when(membershipRepository.findByGroupIdAndUserId(10L, 2L))
                .thenReturn(Optional.of(UserGroupMembership.builder()
                        .group(group)
                        .user(moderator)
                        .groupRole(GroupRole.MODERATOR)
                        .build()));

        service.rejectGroupPost(99L, reason);

        assertThat(post.getStatus()).isEqualTo(PostStatus.REJECTED);
        assertThat(post.getRejectionReason()).isEqualTo(normalizedReason);
        assertThat(post.getReviewer()).isEqualTo(moderator);
        verify(groupPostRepository).save(post);
        verify(notificationService).createNotificationForUser(
                author,
                "Bài viết bị từ chối",
                "Bài viết của bạn trong nhóm bị từ chối. Lý do: " + normalizedReason,
                NotificationType.SYSTEM,
                "GROUP_POST",
                10L
        );
    }

    @Test
    void toggleArticleLike_usesArticleRowLockBeforeChangingLike() {
        CommunityKnowledgeServiceImpl service = service();
        User member = user(2L, "member@example.com", Role.USER);
        Article article = Article.builder()
                .title("Health article")
                .content("Content")
                .author(user(3L, "author@example.com", Role.USER))
                .build();
        article.setId(99L);
        SecurityContextHolder.getContext().setAuthentication(authenticated(member.getEmail()));

        when(userRepository.findByEmail(member.getEmail())).thenReturn(Optional.of(member));
        when(articleRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(article));
        when(articleLikeRepository.findByArticleIdAndUserId(99L, 2L)).thenReturn(Optional.empty());
        when(articleLikeRepository.countByArticleId(99L)).thenReturn(1L);

        var response = service.toggleArticleLike(99L);

        assertThat(response.isLikedByMe()).isTrue();
        assertThat(response.getLikeCount()).isEqualTo(1L);
        var inOrder = inOrder(articleRepository, articleLikeRepository);
        inOrder.verify(articleRepository).findByIdForUpdate(99L);
        inOrder.verify(articleLikeRepository).findByArticleIdAndUserId(99L, 2L);
        inOrder.verify(articleLikeRepository).save(any());
        verify(articleRepository, never()).findById(99L);
    }
    @Test
    void toggleGroupPostLike_usesPostRowLockBeforeChangingLike() {
        CommunityKnowledgeServiceImpl service = service();
        User member = user(2L, "member@example.com", Role.USER);
        GroupPost post = post(99L, group(10L), user(3L, "author@example.com", Role.USER));
        post.setStatus(PostStatus.APPROVED);
        SecurityContextHolder.getContext().setAuthentication(authenticated(member.getEmail()));

        when(userRepository.findByEmail(member.getEmail())).thenReturn(Optional.of(member));
        when(groupPostRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(post));
        when(membershipRepository.existsByGroupIdAndUserId(10L, 2L)).thenReturn(true);
        when(groupPostLikeRepository.findByGroupPostIdAndUserId(99L, 2L)).thenReturn(Optional.empty());
        when(groupPostLikeRepository.countByGroupPostId(99L)).thenReturn(1L);

        var response = service.toggleGroupPostLike(99L);

        assertThat(response.isLikedByMe()).isTrue();
        assertThat(response.getLikeCount()).isEqualTo(1L);
        verify(groupPostRepository).findByIdForUpdate(99L);
        verify(groupPostRepository, never()).findById(99L);
        verify(groupPostLikeRepository).save(any());
    }
    @Test
    void getGroupPosts_batchesEngagementQueriesForPage() {
        CommunityKnowledgeServiceImpl service = service();
        User member = user(2L, "member@example.com", Role.USER);
        ChatGroup group = group(10L);
        GroupPost first = post(101L, group, user(3L, "author-1@example.com", Role.USER));
        GroupPost second = post(102L, group, user(4L, "author-2@example.com", Role.USER));
        first.setStatus(PostStatus.APPROVED);
        second.setStatus(PostStatus.APPROVED);
        SecurityContextHolder.getContext().setAuthentication(authenticated(member.getEmail()));

        GroupPostCountProjection likeSummary = org.mockito.Mockito.mock(GroupPostCountProjection.class);
        GroupPostCountProjection commentSummary = org.mockito.Mockito.mock(GroupPostCountProjection.class);
        when(likeSummary.getPostId()).thenReturn(101L);
        when(likeSummary.getCount()).thenReturn(3L);
        when(commentSummary.getPostId()).thenReturn(102L);
        when(commentSummary.getCount()).thenReturn(2L);

        when(userRepository.findByEmail(member.getEmail())).thenReturn(Optional.of(member));
        when(chatGroupRepository.findById(10L)).thenReturn(Optional.of(group));
        when(membershipRepository.existsByGroupIdAndUserId(10L, 2L)).thenReturn(true);
        when(groupPostRepository.findAllByChatGroupIdAndStatusOrderByCreatedAtDesc(
                10L, PostStatus.APPROVED, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(first, second), PageRequest.of(0, 20), 2));
        when(groupPostLikeRepository.countByGroupPostIdIn(List.of(101L, 102L)))
                .thenReturn(List.of(likeSummary));
        when(groupPostCommentRepository.countByGroupPostIdIn(List.of(101L, 102L)))
                .thenReturn(List.of(commentSummary));
        when(groupPostLikeRepository.findGroupPostIdsLikedByUser(List.of(101L, 102L), 2L))
                .thenReturn(List.of(101L));

        var response = service.getGroupPosts(10L, PageRequest.of(0, 20));

        assertThat(response.getContent()).hasSize(2);
        assertThat(response.getContent().get(0).getLikeCount()).isEqualTo(3L);
        assertThat(response.getContent().get(0).isLikedByMe()).isTrue();
        assertThat(response.getContent().get(1).getCommentCount()).isEqualTo(2L);
        verify(groupPostLikeRepository, never()).countByGroupPostId(any());
        verify(groupPostLikeRepository, never()).existsByGroupPostIdAndUserId(any(), any());
        verify(groupPostCommentRepository, never()).countByGroupPostIdAndDeletedAtIsNull(any());
    }
    @Test
    void getChatGroups_batchesMembershipLookupForPublicAndPrivateDiscovery() {
        CommunityKnowledgeServiceImpl service = service();
        User member = user(2L, "member@example.com", Role.USER);
        ChatGroup publicGroup = group(20L);
        ChatGroup joinedPrivateGroup = ChatGroup.builder()
                .name("Private joined")
                .isPrivate(true)
                .build();
        joinedPrivateGroup.setId(21L);
        ChatGroup outsiderPrivateGroup = ChatGroup.builder()
                .name("Private outsider")
                .isPrivate(true)
                .build();
        outsiderPrivateGroup.setId(22L);
        SecurityContextHolder.getContext().setAuthentication(authenticated(member.getEmail()));

        when(userRepository.findByEmail(member.getEmail())).thenReturn(Optional.of(member));
        when(chatGroupRepository.searchGroups(null, null))
                .thenReturn(List.of(publicGroup, joinedPrivateGroup, outsiderPrivateGroup));
        when(membershipRepository.findGroupIdsByUserIdAndGroupIdIn(2L, List.of(20L, 21L, 22L)))
                .thenReturn(Set.of(21L));

        var response = service.getChatGroups(null, null);

        assertThat(response).extracting(ChatGroupResponse::getId)
                .containsExactly(20L, 21L);
        assertThat(response.get(0).isJoined()).isFalse();
        assertThat(response.get(1).isJoined()).isTrue();
        verify(membershipRepository).findGroupIdsByUserIdAndGroupIdIn(2L, List.of(20L, 21L, 22L));
        verify(membershipRepository).countByGroupIdIn(List.of(20L, 21L, 22L));
        verify(groupPostRepository).findLatestByChatGroupIdIn(List.of(20L, 21L, 22L), PostStatus.APPROVED);
        verify(membershipRepository, never()).existsByGroupIdAndUserId(anyLong(), anyLong());
    }
    @Test
    void getDiscoverChatGroups_batchesMembershipLookupAndAvoidsPerGroupChecks() {
        CommunityKnowledgeServiceImpl service = service();
        User member = user(2L, "member@example.com", Role.USER);
        ChatGroup joinedGroup = group(10L);
        ChatGroup availableGroup = group(11L);
        SecurityContextHolder.getContext().setAuthentication(authenticated(member.getEmail()));

        when(userRepository.findByEmail(member.getEmail())).thenReturn(Optional.of(member));
        when(chatGroupRepository.searchGroups(null, null)).thenReturn(List.of(joinedGroup, availableGroup));
        when(membershipRepository.findGroupIdsByUserIdAndGroupIdIn(2L, List.of(10L, 11L)))
                .thenReturn(Set.of(10L));

        var response = service.getDiscoverChatGroups(null);

        assertThat(response).hasSize(1);
        assertThat(response.get(0).getId()).isEqualTo(11L);
        assertThat(response.get(0).isJoined()).isFalse();
        verify(membershipRepository).findGroupIdsByUserIdAndGroupIdIn(2L, List.of(10L, 11L));
        verify(membershipRepository).countByGroupIdIn(List.of(10L, 11L));
        verify(groupPostRepository).findLatestByChatGroupIdIn(List.of(10L, 11L), PostStatus.APPROVED);
        verify(membershipRepository, never()).existsByGroupIdAndUserId(anyLong(), anyLong());
    }

    @Test
    void getArticles_batchesEngagementQueriesForMultipleArticles() {
        CommunityKnowledgeServiceImpl service = service();
        User author = user(3L, "author@example.com", Role.USER);
        User currentUser = user(2L, "user@example.com", Role.USER);

        Article article1 = Article.builder()
                .title("Title 1")
                .content("Content 1")
                .author(author)
                .build();
        article1.setId(101L);

        Article article2 = Article.builder()
                .title("Title 2")
                .content("Content 2")
                .author(author)
                .build();
        article2.setId(102L);

        SecurityContextHolder.getContext().setAuthentication(authenticated(currentUser.getEmail()));
        when(userRepository.findByEmail(currentUser.getEmail())).thenReturn(Optional.of(currentUser));
        when(articleRepository.findTop100ByOrderByCreatedAtDescIdDesc()).thenReturn(List.of(article1, article2));

        ArticleLikeRepository.ArticleCountProjection likeSummary = org.mockito.Mockito.mock(ArticleLikeRepository.ArticleCountProjection.class);
        when(likeSummary.getArticleId()).thenReturn(101L);
        when(likeSummary.getCount()).thenReturn(5L);

        ArticleCommentRepository.ArticleCountProjection commentSummary = org.mockito.Mockito.mock(ArticleCommentRepository.ArticleCountProjection.class);
        when(commentSummary.getArticleId()).thenReturn(102L);
        when(commentSummary.getCount()).thenReturn(3L);

        when(articleLikeRepository.countByArticleIdIn(List.of(101L, 102L)))
                .thenReturn(List.of(likeSummary));
        when(articleCommentRepository.countByArticleIdIn(List.of(101L, 102L)))
                .thenReturn(List.of(commentSummary));
        when(articleLikeRepository.findArticleIdsLikedByUser(List.of(101L, 102L), 2L))
                .thenReturn(List.of(101L));

        var response = service.getArticles();

        assertThat(response).hasSize(2);
        assertThat(response.get(0).getId()).isEqualTo(101L);
        assertThat(response.get(0).getLikeCount()).isEqualTo(5L);
        assertThat(response.get(0).getCommentCount()).isEqualTo(0L);
        assertThat(response.get(0).isLikedByMe()).isTrue();
        assertThat(response.get(0).getAuthorId()).isEqualTo(3L);

        assertThat(response.get(1).getId()).isEqualTo(102L);
        assertThat(response.get(1).getLikeCount()).isEqualTo(0L);
        assertThat(response.get(1).getCommentCount()).isEqualTo(3L);
        assertThat(response.get(1).isLikedByMe()).isFalse();
        assertThat(response.get(1).getAuthorId()).isEqualTo(3L);

        verify(articleLikeRepository, never()).countByArticleId(any());
        verify(articleCommentRepository, never()).countByArticleId(any());
        verify(articleLikeRepository, never()).existsByArticleIdAndUserId(any(), any());
    }

    @Test
    void getArticles_returnsEmptyListWithoutCallingBatchQueriesWhenNoArticles() {
        CommunityKnowledgeServiceImpl service = service();
        when(articleRepository.findTop100ByOrderByCreatedAtDescIdDesc()).thenReturn(List.of());

        var response = service.getArticles();

        assertThat(response).isEmpty();
        verify(userRepository, never()).findByEmail(any());
        verify(articleLikeRepository, never()).countByArticleIdIn(any());
        verify(articleCommentRepository, never()).countByArticleIdIn(any());
        verify(doctorVerificationRepository, never()).findAllByUserIdIn(any());
        verify(chatGroupRepository, never()).findByLeadDoctorIdInAndIsPrivateTrue(any());
        verify(chatGroupRepository, never()).findByIsPrivateFalseAndCategoryInIgnoreCase(any());
    }

    @Test
    void getArticles_batchesDoctorVerificationAndChatGroupMetadataForDoctorArticles() {
        CommunityKnowledgeServiceImpl service = service();

        User doctor1 = user(10L, "doc1@example.com", Role.DOCTOR);
        User doctor2 = user(11L, "doc2@example.com", Role.DOCTOR);
        User regularUser = user(12L, "user@example.com", Role.USER);

        Article article1 = Article.builder()
                .title("Doctor 1 Article")
                .content("Content 1")
                .author(doctor1)
                .build();
        article1.setId(201L);

        Article article2 = Article.builder()
                .title("Doctor 2 Article")
                .content("Content 2")
                .author(doctor2)
                .build();
        article2.setId(202L);

        Article article3 = Article.builder()
                .title("Regular User Article")
                .content("Content 3")
                .author(regularUser)
                .build();
        article3.setId(203L);

        DoctorVerification dv1 = DoctorVerification.builder()
                .user(doctor1)
                .specialty("Nhi khoa")
                .hospitalName("Bệnh viện Nhi")
                .status(VerificationStatus.APPROVED)
                .build();

        DoctorVerification dv2 = DoctorVerification.builder()
                .user(doctor2)
                .specialty("Tim mạch")
                .hospitalName("Bệnh viện Tim")
                .status(VerificationStatus.APPROVED)
                .build();

        ChatGroup privateGroup1 = ChatGroup.builder()
                .name("Phòng khám Dr 1")
                .isPrivate(true)
                .leadDoctor(doctor1)
                .build();
        privateGroup1.setId(301L);

        ChatGroup publicGroupNhi = ChatGroup.builder()
                .name("Cộng đồng Nhi khoa")
                .category("Nhi khoa")
                .isPrivate(false)
                .build();
        publicGroupNhi.setId(401L);

        ChatGroup publicGroupTim = ChatGroup.builder()
                .name("Cộng đồng Tim mạch")
                .category("Tim mạch")
                .isPrivate(false)
                .build();
        publicGroupTim.setId(402L);

        when(articleRepository.findTop100ByOrderByCreatedAtDescIdDesc()).thenReturn(List.of(article1, article2, article3));

        when(articleLikeRepository.countByArticleIdIn(any())).thenReturn(List.of());
        when(articleCommentRepository.countByArticleIdIn(any())).thenReturn(List.of());

        when(doctorVerificationRepository.findAllByUserIdIn(Set.of(10L, 11L)))
                .thenReturn(List.of(dv1, dv2));
        when(chatGroupRepository.findByLeadDoctorIdInAndIsPrivateTrue(Set.of(10L, 11L, 12L)))
                .thenReturn(List.of(privateGroup1));
        when(chatGroupRepository.findByIsPrivateFalseAndCategoryInIgnoreCase(Set.of("nhi khoa", "tim mạch")))
                .thenReturn(List.of(publicGroupNhi, publicGroupTim));

        List<ArticleResponse> responses = service.getArticles();

        assertThat(responses).hasSize(3);

        // Article 1 (Doctor 1)
        ArticleResponse r1 = responses.get(0);
        assertThat(r1.getId()).isEqualTo(201L);
        assertThat(r1.getAuthorSpecialty()).isEqualTo("Nhi khoa");
        assertThat(r1.getAuthorHospitalName()).isEqualTo("Bệnh viện Nhi");
        assertThat(r1.getAuthorPrivateGroupId()).isEqualTo(301L);
        assertThat(r1.getAuthorSpecialtyGroupId()).isEqualTo(401L);

        // Article 2 (Doctor 2)
        ArticleResponse r2 = responses.get(1);
        assertThat(r2.getId()).isEqualTo(202L);
        assertThat(r2.getAuthorSpecialty()).isEqualTo("Tim mạch");
        assertThat(r2.getAuthorHospitalName()).isEqualTo("Bệnh viện Tim");
        assertThat(r2.getAuthorPrivateGroupId()).isNull();
        assertThat(r2.getAuthorSpecialtyGroupId()).isEqualTo(402L);

        // Article 3 (Regular User)
        ArticleResponse r3 = responses.get(2);
        assertThat(r3.getId()).isEqualTo(203L);
        assertThat(r3.getAuthorSpecialty()).isNull();
        assertThat(r3.getAuthorHospitalName()).isNull();
        assertThat(r3.getAuthorPrivateGroupId()).isNull();
        assertThat(r3.getAuthorSpecialtyGroupId()).isNull();

        // Verify batch methods called exactly once
        verify(doctorVerificationRepository).findAllByUserIdIn(Set.of(10L, 11L));
        verify(chatGroupRepository).findByLeadDoctorIdInAndIsPrivateTrue(Set.of(10L, 11L, 12L));
        verify(chatGroupRepository).findByIsPrivateFalseAndCategoryInIgnoreCase(Set.of("nhi khoa", "tim mạch"));

        // Verify per-item methods were NEVER called
        verify(doctorVerificationRepository, never()).findByUserId(any());
        verify(chatGroupRepository, never()).findByLeadDoctorIdAndIsPrivateTrue(any());
        verify(chatGroupRepository, never()).findFirstByCategoryIgnoreCaseAndIsPrivateFalse(any());
    }

    @Test
    void getGroupMembers_regularMemberSeesNullEmailForOtherMemberButRetainsOtherFields() {
        CommunityKnowledgeServiceImpl service = service();
        User currentUser = user(2L, "current@example.com", Role.USER);
        User otherMember = user(3L, "other@example.com", Role.USER);
        otherMember.setFullName("Other User");
        otherMember.setAvatarUrl("http://avatar.jpg");
        otherMember.setIsActive(true);

        ChatGroup group = group(10L);
        UserGroupMembership membership = UserGroupMembership.builder()
                .group(group)
                .user(otherMember)
                .groupRole(GroupRole.MEMBER)
                .build();

        SecurityContextHolder.getContext().setAuthentication(authenticated(currentUser.getEmail()));
        when(userRepository.findByEmail(currentUser.getEmail())).thenReturn(Optional.of(currentUser));
        when(chatGroupRepository.findById(10L)).thenReturn(Optional.of(group));
        when(membershipRepository.existsByGroupIdAndUserId(10L, 2L)).thenReturn(true);
        when(membershipRepository.findTop100ByGroupIdOrderByGroupRoleDescJoinedAtAscIdAsc(10L))
                .thenReturn(List.of(membership));

        List<GroupMemberResponse> members = service.getGroupMembers(10L);

        assertThat(members).hasSize(1);
        GroupMemberResponse response = members.get(0);
        assertThat(response.getUserId()).isEqualTo(3L);
        assertThat(response.getFullName()).isEqualTo("Other User");
        assertThat(response.getEmail()).isNull();
        assertThat(response.getAvatarUrl()).isEqualTo("http://avatar.jpg");
        assertThat(response.getRole()).isEqualTo(GroupRole.MEMBER);
        assertThat(response.isActive()).isTrue();
    }

    @Test
    void getGroupMembersPage_preservesAuthorizationAndEmailPrivacy() {
        CommunityKnowledgeServiceImpl service = service();
        User currentUser = user(2L, "current@example.com", Role.USER);
        User otherMember = user(3L, "other@example.com", Role.USER);
        otherMember.setFullName("Other User");
        ChatGroup group = group(10L);
        UserGroupMembership membership = UserGroupMembership.builder()
                .group(group)
                .user(otherMember)
                .groupRole(GroupRole.MEMBER)
                .build();

        SecurityContextHolder.getContext().setAuthentication(authenticated(currentUser.getEmail()));
        when(userRepository.findByEmail(currentUser.getEmail())).thenReturn(Optional.of(currentUser));
        when(chatGroupRepository.findById(10L)).thenReturn(Optional.of(group));
        when(membershipRepository.existsByGroupIdAndUserId(10L, 2L)).thenReturn(true);
        when(membershipRepository.searchMembersByGroupId(10L, "other", PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(membership), PageRequest.of(0, 20), 1));

        var response = service.getGroupMembersPage(10L, " other ", PageRequest.of(0, 20));

        assertThat(response.getContent()).hasSize(1);
        assertThat(response.getTotalElements()).isEqualTo(1);
        assertThat(response.getContent().get(0).getEmail()).isNull();
        verify(membershipRepository).searchMembersByGroupId(10L, "other", PageRequest.of(0, 20));
    }

    @Test
    void getGroupMembers_memberSeesOwnEmail() {
        CommunityKnowledgeServiceImpl service = service();
        User currentUser = user(2L, "current@example.com", Role.USER);
        currentUser.setFullName("Current User");

        ChatGroup group = group(10L);
        UserGroupMembership membership = UserGroupMembership.builder()
                .group(group)
                .user(currentUser)
                .groupRole(GroupRole.MEMBER)
                .build();

        SecurityContextHolder.getContext().setAuthentication(authenticated(currentUser.getEmail()));
        when(userRepository.findByEmail(currentUser.getEmail())).thenReturn(Optional.of(currentUser));
        when(chatGroupRepository.findById(10L)).thenReturn(Optional.of(group));
        when(membershipRepository.existsByGroupIdAndUserId(10L, 2L)).thenReturn(true);
        when(membershipRepository.findTop100ByGroupIdOrderByGroupRoleDescJoinedAtAscIdAsc(10L))
                .thenReturn(List.of(membership));

        List<GroupMemberResponse> members = service.getGroupMembers(10L);

        assertThat(members).hasSize(1);
        GroupMemberResponse response = members.get(0);
        assertThat(response.getUserId()).isEqualTo(2L);
        assertThat(response.getEmail()).isEqualTo("current@example.com");
    }

    @Test
    void getGroupMembers_systemAdminSeesAllEmails() {
        CommunityKnowledgeServiceImpl service = service();
        User admin = user(1L, "admin@example.com", Role.ADMIN);
        User otherMember = user(3L, "other@example.com", Role.USER);

        ChatGroup group = group(10L);
        UserGroupMembership membership = UserGroupMembership.builder()
                .group(group)
                .user(otherMember)
                .groupRole(GroupRole.MEMBER)
                .build();

        SecurityContextHolder.getContext().setAuthentication(authenticated(admin.getEmail()));
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(chatGroupRepository.findById(10L)).thenReturn(Optional.of(group));
        when(membershipRepository.findTop100ByGroupIdOrderByGroupRoleDescJoinedAtAscIdAsc(10L))
                .thenReturn(List.of(membership));

        List<GroupMemberResponse> members = service.getGroupMembers(10L);

        assertThat(members).hasSize(1);
        GroupMemberResponse response = members.get(0);
        assertThat(response.getUserId()).isEqualTo(3L);
        assertThat(response.getEmail()).isEqualTo("other@example.com");
    }

    @Test
    void getGroupGovernanceAuditLogs_boundsRepositoryQueryToRecentWindow() {
        CommunityKnowledgeServiceImpl service = service();
        User admin = user(1L, "admin@example.com", Role.ADMIN);
        ChatGroup group = group(10L);

        SecurityContextHolder.getContext().setAuthentication(authenticated(admin.getEmail()));
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(chatGroupRepository.findById(10L)).thenReturn(Optional.of(group));
        when(groupGovernanceAuditLogRepository.findRecentByGroupIdWithUsers(anyLong(), any(Pageable.class)))
                .thenReturn(List.of());

        assertThat(service.getGroupGovernanceAuditLogs(10L)).isEmpty();

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(groupGovernanceAuditLogRepository).findRecentByGroupIdWithUsers(anyLong(), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageNumber()).isZero();
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(200);
    }

    private CommunityKnowledgeServiceImpl service() {
        return new CommunityKnowledgeServiceImpl(
                articleRepository,
                articleLikeRepository,
                articleCommentRepository,
                chatGroupRepository,
                groupCreationRequestRepository,
                groupCreationAuditLogRepository,
                groupGovernanceAuditLogRepository,
                groupPostRepository,
                groupPostLikeRepository,
                groupPostCommentRepository,
                membershipRepository,
                reportTicketRepository,
                userRepository,
                doctorVerificationRepository,
                doctorCredentialPolicy,
                redisAtomicCounter,
                notificationService
        );
    }

    private static CreateGroupCreationRequest groupRequestPayload() {
        CreateGroupCreationRequest request = new CreateGroupCreationRequest();
        request.setName("Cong dong Nhi");
        request.setShortDescription("Mo ta");
        request.setDetailedPurpose("Muc dich");
        request.setCategory("Nhi khoa");
        request.setGroupType("SPECIALTY_PUBLIC");
        return request;
    }

    private static User user(Long id, String email, Role role) {
        User user = User.builder()
                .email(email)
                .passwordHash("hashed")
                .fullName(email)
                .role(role)
                .isActive(true)
                .build();
        user.setId(id);
        return user;
    }

    private static ChatGroup group(Long id) {
        ChatGroup group = ChatGroup.builder()
                .name("Pediatrics")
                .isPrivate(false)
                .build();
        group.setId(id);
        return group;
    }

    private static GroupPost post(Long id, ChatGroup group, User author) {
        GroupPost post = GroupPost.builder()
                .chatGroup(group)
                .author(author)
                .title("Title")
                .content("Content")
                .build();
        post.setId(id);
        return post;
    }

    private static UsernamePasswordAuthenticationToken authenticated(String email) {
        return new UsernamePasswordAuthenticationToken(
                email,
                "n/a",
                AuthorityUtils.NO_AUTHORITIES
        );
    }
}
