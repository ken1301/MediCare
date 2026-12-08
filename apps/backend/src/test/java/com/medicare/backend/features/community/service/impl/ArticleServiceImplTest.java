package com.medicare.backend.features.community.service.impl;

import com.medicare.backend.core.exception.BadRequestException;
import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.auth.enums.Role;
import com.medicare.backend.features.auth.repository.UserRepository;
import com.medicare.backend.features.community.dto.request.CreateArticleCommentRequest;
import com.medicare.backend.features.community.dto.request.CreateArticleRequest;
import com.medicare.backend.features.community.dto.request.ReportPostRequest;
import com.medicare.backend.features.community.dto.response.ArticleAuthorCardResponse;
import com.medicare.backend.features.community.dto.response.ArticleCommentResponse;
import com.medicare.backend.features.community.dto.response.ArticleResponse;
import com.medicare.backend.features.community.entity.Article;
import com.medicare.backend.features.community.entity.ArticleComment;
import com.medicare.backend.features.community.entity.ReportTicket;
import com.medicare.backend.features.community.enums.ReportStatus;
import com.medicare.backend.features.community.repository.ArticleCommentLikeRepository;
import com.medicare.backend.features.community.repository.ArticleCommentRepository;
import com.medicare.backend.features.community.repository.ArticleImageRepository;
import com.medicare.backend.features.community.repository.ArticleLikeRepository;
import com.medicare.backend.features.community.repository.ArticleRepository;
import com.medicare.backend.features.community.repository.ChatGroupRepository;
import com.medicare.backend.features.community.repository.ReportTicketRepository;
import com.medicare.backend.features.doctorverification.repository.DoctorVerificationRepository;
import com.medicare.backend.features.doctorverification.service.DoctorCredentialPolicy;
import com.medicare.backend.features.notification.enums.NotificationType;
import com.medicare.backend.features.notification.service.NotificationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ArticleServiceImplTest {

    private static final String IMAGE_PATH = "articles/2026/12/0f8fad5b-d9cb-469f-a165-70867728950e.jpg";

    @Mock private ArticleRepository articleRepository;
    @Mock private ArticleLikeRepository articleLikeRepository;
    @Mock private ArticleCommentRepository articleCommentRepository;
    @Mock private ArticleCommentLikeRepository articleCommentLikeRepository;
    @Mock private ArticleImageRepository articleImageRepository;
    @Mock private ReportTicketRepository reportTicketRepository;
    @Mock private ChatGroupRepository chatGroupRepository;
    @Mock private UserRepository userRepository;
    @Mock private DoctorVerificationRepository doctorVerificationRepository;
    @Mock private DoctorCredentialPolicy doctorCredentialPolicy;
    @Mock private NotificationService notificationService;

    private final User admin = user(1L, Role.ADMIN);
    private final User doctor = user(2L, Role.DOCTOR);
    private final User otherDoctor = user(3L, Role.DOCTOR);
    private final User patient = user(4L, Role.USER);
    private final User otherPatient = user(5L, Role.USER);

    @BeforeEach
    void eligibleDoctors() {
        lenient().when(doctorCredentialPolicy.isEligibleDoctor(any(User.class))).thenReturn(true);
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    // ---------------------------------------------------------------- create / validation

    @Test
    void createArticle_rejectsMissingRequestBeforeRepositoryAccess() {
        assertThatThrownBy(() -> service().createArticle(null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("bài viết");
        verifyNoInteractions(articleRepository, userRepository);
    }

    @Test
    void createArticle_rejectsMissingOrOversizedFieldsBeforeAuthentication() {
        CreateArticleRequest request = draft(" ", null);
        assertThatThrownBy(() -> service().createArticle(request)).hasMessageContaining("Tiêu đề");

        request.setTitle("t".repeat(201));
        request.setContent("ok");
        assertThatThrownBy(() -> service().createArticle(request)).hasMessageContaining("Tiêu đề bài viết");

        request.setTitle("ok");
        request.setContent("c".repeat(20001));
        assertThatThrownBy(() -> service().createArticle(request)).hasMessageContaining("Nội dung bài viết");

        request.setContent("ok");
        request.setTags("x".repeat(501));
        assertThatThrownBy(() -> service().createArticle(request)).hasMessageContaining("Thẻ");

        verifyNoInteractions(articleRepository, userRepository);
    }

    @Test
    void createArticle_rejectsImagesNotUploadedThroughMediCareAndMoreThanSix() {
        CreateArticleRequest external = draft("Title", "Content");
        external.setImageUrls(List.of("https://evil.example/cat.jpg"));
        assertThatThrownBy(() -> service().createArticle(external))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("tải lên qua MediCare");

        CreateArticleRequest tooMany = draft("Title", "Content");
        tooMany.setImageUrls(List.of(IMAGE_PATH, IMAGE_PATH, IMAGE_PATH, IMAGE_PATH, IMAGE_PATH, IMAGE_PATH, IMAGE_PATH));
        assertThatThrownBy(() -> service().createArticle(tooMany)).hasMessageContaining("tối đa 6");

        verifyNoInteractions(articleRepository);
    }

    @Test
    void toStoredImagePath_acceptsUploadUrlAndStripsHostAndQuery() {
        assertThat(ArticleServiceImpl.toStoredImagePath(
                "http://127.0.0.1:8080/api/v1/media/files/" + IMAGE_PATH + "?v=2")).isEqualTo(IMAGE_PATH);
        assertThat(ArticleServiceImpl.toStoredImagePath(IMAGE_PATH)).isEqualTo(IMAGE_PATH);
        assertThatThrownBy(() -> ArticleServiceImpl.toStoredImagePath("articles/../secrets.jpg"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> ArticleServiceImpl.toStoredImagePath("avatars/2026/12/x.jpg"))
                .isInstanceOf(BadRequestException.class);
        assertThat(ArticleServiceImpl.publicImageUrl(IMAGE_PATH)).isEqualTo("/media/files/" + IMAGE_PATH);
    }

    @Test
    void createArticle_rejectsPatientsAndIneligibleDoctors() {
        login(patient);
        assertThatThrownBy(() -> service().createArticle(draft("Title", "Content")))
                .isInstanceOf(AccessDeniedException.class);

        login(doctor);
        when(doctorCredentialPolicy.isEligibleDoctor(doctor)).thenReturn(false);
        assertThatThrownBy(() -> service().createArticle(draft("Title", "Content")))
                .isInstanceOf(AccessDeniedException.class);

        verify(articleRepository, never()).save(any());
    }

    @Test
    void createArticle_storesImagesInOrderAndExposesOwnerPermissions() {
        login(doctor);
        when(articleRepository.save(any(Article.class))).thenAnswer(invocation -> {
            Article saved = invocation.getArgument(0);
            saved.setId(50L);
            return saved;
        });
        CreateArticleRequest request = draft("Title", "Content");
        String second = "articles/2026/12/1f8fad5b-d9cb-469f-a165-70867728950e.png";
        request.setImageUrls(List.of("http://host/api/v1/media/files/" + IMAGE_PATH, second));

        ArticleResponse response = service().createArticle(request);

        ArgumentCaptor<Article> captor = ArgumentCaptor.forClass(Article.class);
        verify(articleRepository).save(captor.capture());
        Article saved = captor.getValue();
        assertThat(saved.getImages()).extracting("imageUrl").containsExactly(IMAGE_PATH, second);
        assertThat(saved.getImages()).extracting("sortOrder").containsExactly(0, 1);
        assertThat(saved.getImageUrl()).isEqualTo(IMAGE_PATH);
        assertThat(response.isCanEdit()).isTrue();
        assertThat(response.isCanDelete()).isTrue();
        assertThat(response.isCanPin()).isFalse();
        assertThat(response.isCanReport()).isFalse();
    }

    // ---------------------------------------------------------------- update

    @Test
    void updateArticle_onlyTheAuthorEdits_evenAdminsCannotEditOthers() {
        Article article = article(10L, doctor);
        when(articleRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(article));

        login(otherDoctor);
        assertThatThrownBy(() -> service().updateArticle(10L, draft("New", "Body")))
                .isInstanceOf(AccessDeniedException.class);
        login(admin);
        assertThatThrownBy(() -> service().updateArticle(10L, draft("New", "Body")))
                .isInstanceOf(AccessDeniedException.class);

        verify(articleRepository, never()).save(any());
    }

    @Test
    void updateArticle_byAuthorMarksTheArticleEdited() {
        Article article = article(10L, doctor);
        login(doctor);
        when(articleRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(article));
        when(articleRepository.save(article)).thenReturn(article);

        ArticleResponse response = service().updateArticle(10L, draft("New title", "Body"));

        assertThat(article.getTitle()).isEqualTo("New title");
        assertThat(article.getEditedAt()).isNotNull();
        assertThat(response.getEditedAt()).isNotNull();
    }

    // ---------------------------------------------------------------- delete

    @Test
    void deleteArticle_byAdminSoftDeletesResolvesReportsAndNotifiesAuthor() {
        Article article = article(10L, doctor);
        article.setPinnedAt(Instant.now());
        ReportTicket articleReport = ReportTicket.builder().reportedArticle(article).reason("spam").build();
        ReportTicket commentReport = ReportTicket.builder().reason("spam").build();
        login(admin);
        when(articleRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(article));
        when(reportTicketRepository.findAllByReportedArticleIdAndStatus(10L, ReportStatus.PENDING))
                .thenReturn(List.of(articleReport));
        when(articleCommentRepository.findLiveIdsByArticleId(10L)).thenReturn(List.of(70L));
        when(reportTicketRepository.findAllByReportedArticleCommentIdInAndStatus(List.of(70L), ReportStatus.PENDING))
                .thenReturn(List.of(commentReport));

        service().deleteArticle(10L);

        assertThat(article.getDeletedAt()).isNotNull();
        assertThat(article.getDeletedBy()).isEqualTo(admin);
        assertThat(article.getPinnedAt()).isNull();
        assertThat(articleReport.getStatus()).isEqualTo(ReportStatus.RESOLVED);
        assertThat(commentReport.getStatus()).isEqualTo(ReportStatus.RESOLVED);
        verify(articleRepository, never()).delete(any());
        verify(notificationService).createNotificationForUser(eq(doctor), anyString(), anyString(),
                eq(NotificationType.SYSTEM), eq("ARTICLE"), eq(10L));
    }

    @Test
    void deleteArticle_byAuthorDoesNotNotifyThemselves() {
        Article article = article(10L, doctor);
        login(doctor);
        when(articleRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(article));

        service().deleteArticle(10L);

        assertThat(article.getDeletedAt()).isNotNull();
        verifyNoInteractions(notificationService);
    }

    @Test
    void deleteArticle_rejectsOtherDoctorsAndIgnoresSecondDelete() {
        Article article = article(10L, doctor);
        when(articleRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(article));

        login(otherDoctor);
        assertThatThrownBy(() -> service().deleteArticle(10L)).isInstanceOf(AccessDeniedException.class);
        verify(articleRepository, never()).save(any());

        article.setDeletedAt(Instant.now());
        login(admin);
        service().deleteArticle(10L);
        verify(articleRepository, never()).save(any());
    }

    // ---------------------------------------------------------------- pin

    @Test
    void setPinned_isAdminOnlyAndCappedAtThree() {
        login(doctor);
        assertThatThrownBy(() -> service().setPinned(10L, true)).isInstanceOf(AccessDeniedException.class);

        Article article = article(10L, doctor);
        login(admin);
        when(articleRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(article));
        when(articleRepository.countByPinnedAtIsNotNullAndDeletedAtIsNull()).thenReturn(3L);
        assertThatThrownBy(() -> service().setPinned(10L, true))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("tối đa 3");

        when(articleRepository.countByPinnedAtIsNotNullAndDeletedAtIsNull()).thenReturn(2L);
        when(articleRepository.save(article)).thenReturn(article);
        assertThat(service().setPinned(10L, true).isPinned()).isTrue();
    }

    // ---------------------------------------------------------------- report

    @Test
    void reportArticle_blocksSelfAdminAndDuplicateReports() {
        Article article = article(10L, doctor);
        when(articleRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(article));

        login(doctor);
        assertThatThrownBy(() -> service().reportArticle(10L, reason())).hasMessageContaining("chính mình");
        login(admin);
        assertThatThrownBy(() -> service().reportArticle(10L, reason())).hasMessageContaining("Quản trị viên");
        login(patient);
        when(reportTicketRepository.existsByReporterIdAndReportedArticleIdAndStatus(4L, 10L, ReportStatus.PENDING))
                .thenReturn(true);
        assertThatThrownBy(() -> service().reportArticle(10L, reason())).hasMessageContaining("đã báo cáo");

        verify(reportTicketRepository, never()).save(any());
    }

    @Test
    void reportArticle_savesTicketPointingAtTheArticle() {
        Article article = article(10L, doctor);
        login(patient);
        when(articleRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(article));

        service().reportArticle(10L, reason());

        ArgumentCaptor<ReportTicket> captor = ArgumentCaptor.forClass(ReportTicket.class);
        verify(reportTicketRepository).save(captor.capture());
        assertThat(captor.getValue().getReportedArticle()).isEqualTo(article);
        assertThat(captor.getValue().getReporter()).isEqualTo(patient);
    }

    // ---------------------------------------------------------------- comments

    @Test
    void createComment_rejectsBadInputBeforeRepositoryAccess() {
        assertThatThrownBy(() -> service().createComment(10L, null)).hasMessageContaining("bình luận");
        CreateArticleCommentRequest blank = comment(" ", null);
        assertThatThrownBy(() -> service().createComment(10L, blank)).hasMessageContaining("Nội dung");
        CreateArticleCommentRequest tooLong = comment("c".repeat(2001), null);
        assertThatThrownBy(() -> service().createComment(10L, tooLong)).hasMessageContaining("Nội dung bình luận");
        assertThatThrownBy(() -> service().createComment(0L, comment("ok", null)))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(articleRepository, articleCommentRepository, userRepository);
    }

    @Test
    void createComment_replyToReplyAttachesToRootAndNotifiesEveryoneButTheActor() {
        Article article = article(10L, doctor);
        ArticleComment root = articleComment(70L, article, patient, null);
        ArticleComment reply = articleComment(71L, article, otherPatient, root);
        login(otherDoctor);
        when(articleRepository.findById(10L)).thenReturn(Optional.of(article));
        when(articleCommentRepository.findById(71L)).thenReturn(Optional.of(reply));
        when(articleCommentRepository.save(any(ArticleComment.class))).thenAnswer(invocation -> {
            ArticleComment saved = invocation.getArgument(0);
            saved.setId(72L);
            return saved;
        });

        ArticleCommentResponse response = service().createComment(10L, comment("@Bình ok", 71L));

        assertThat(response.getParentCommentId()).isEqualTo(70L);
        verify(notificationService).createNotificationForUser(eq(otherPatient), anyString(), anyString(),
                eq(NotificationType.SYSTEM), eq("ARTICLE"), eq(10L));
        verify(notificationService).createNotificationForUser(eq(doctor), anyString(), anyString(),
                eq(NotificationType.SYSTEM), eq("ARTICLE"), eq(10L));
        verify(notificationService, never()).createNotificationForUser(eq(otherDoctor), anyString(), anyString(),
                any(), anyString(), any());
    }

    @Test
    void createComment_onOwnArticleSendsNoNotification() {
        Article article = article(10L, doctor);
        login(doctor);
        when(articleRepository.findById(10L)).thenReturn(Optional.of(article));
        when(articleCommentRepository.save(any(ArticleComment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service().createComment(10L, comment("Cảm ơn mọi người", null));

        verifyNoInteractions(notificationService);
    }

    @Test
    void createComment_onDeletedArticleSaysItWasRemoved() {
        Article article = article(10L, doctor);
        article.setDeletedAt(Instant.now());
        login(patient);
        when(articleRepository.findById(10L)).thenReturn(Optional.of(article));

        assertThatThrownBy(() -> service().createComment(10L, comment("Hi", null)))
                .hasMessage("Bài viết đã bị xóa");
    }

    @Test
    void updateComment_isAuthorOnlyAndMarksEdited() {
        Article article = article(10L, doctor);
        ArticleComment existing = articleComment(70L, article, patient, null);
        when(articleCommentRepository.findByIdForUpdate(70L)).thenReturn(Optional.of(existing));

        login(admin);
        assertThatThrownBy(() -> service().updateComment(70L, comment("Changed", null)))
                .isInstanceOf(AccessDeniedException.class);

        login(patient);
        when(articleCommentRepository.save(existing)).thenReturn(existing);
        ArticleCommentResponse response = service().updateComment(70L, comment("Changed", null));
        assertThat(response.getContent()).isEqualTo("Changed");
        assertThat(response.getEditedAt()).isNotNull();
    }

    @Test
    void deleteComment_allowsArticleAuthorAndResolvesReports_butNotStrangers() {
        Article article = article(10L, doctor);
        ArticleComment existing = articleComment(70L, article, patient, null);
        ReportTicket report = ReportTicket.builder().reportedArticleComment(existing).reason("spam").build();
        when(articleCommentRepository.findByIdForUpdate(70L)).thenReturn(Optional.of(existing));

        login(otherPatient);
        assertThatThrownBy(() -> service().deleteComment(70L)).isInstanceOf(AccessDeniedException.class);

        login(doctor);
        when(reportTicketRepository.findAllByReportedArticleCommentIdInAndStatus(List.of(70L), ReportStatus.PENDING))
                .thenReturn(List.of(report));
        service().deleteComment(70L);

        assertThat(existing.getDeletedAt()).isNotNull();
        assertThat(existing.getDeletedBy()).isEqualTo(doctor);
        assertThat(report.getStatus()).isEqualTo(ReportStatus.RESOLVED);
    }

    @Test
    void reportComment_blocksOwnComment() {
        Article article = article(10L, doctor);
        ArticleComment existing = articleComment(70L, article, patient, null);
        login(patient);
        when(articleCommentRepository.findByIdForUpdate(70L)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service().reportComment(70L, reason())).hasMessageContaining("chính mình");
        verify(reportTicketRepository, never()).save(any());
    }

    @Test
    void toggleArticleLike_rejectsNonPositiveIdBeforeRepositoryAccess() {
        assertThatThrownBy(() -> service().toggleArticleLike(0L)).isInstanceOf(BadRequestException.class);
        verifyNoInteractions(articleRepository, articleLikeRepository);
    }

    // ---------------------------------------------------------------- author card

    @Test
    void getAuthorCard_showsOnlyTheNameOfPatientAuthors() {
        login(otherPatient);
        when(userRepository.findById(4L)).thenReturn(Optional.of(patient));

        ArticleAuthorCardResponse card = service().getAuthorCard(4L);

        assertThat(card.getFullName()).isEqualTo(patient.getFullName());
        assertThat(card.getSpecialty()).isNull();
        assertThat(card.getArticleCount()).isZero();
        assertThat(card.isCanBook()).isFalse();
        verifyNoInteractions(doctorVerificationRepository, articleRepository);
    }

    @Test
    void getAuthorCard_letsPatientsBookEligibleDoctorsOnly() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(doctor));
        when(articleRepository.countByAuthorIdAndDeletedAtIsNull(2L)).thenReturn(4L);

        login(patient);
        ArticleAuthorCardResponse forPatient = service().getAuthorCard(2L);
        assertThat(forPatient.isCanBook()).isTrue();
        assertThat(forPatient.isAcceptingBookings()).isTrue();
        assertThat(forPatient.getArticleCount()).isEqualTo(4L);

        login(otherDoctor);
        assertThat(service().getAuthorCard(2L).isCanBook()).isFalse();

        login(patient);
        when(doctorCredentialPolicy.isEligibleDoctor(doctor)).thenReturn(false);
        ArticleAuthorCardResponse revoked = service().getAuthorCard(2L);
        assertThat(revoked.isCanBook()).isFalse();
        assertThat(revoked.isAcceptingBookings()).isFalse();
    }

    // ---------------------------------------------------------------- helpers

    private ArticleServiceImpl service() {
        return new ArticleServiceImpl(
                articleRepository,
                articleLikeRepository,
                articleCommentRepository,
                articleCommentLikeRepository,
                articleImageRepository,
                reportTicketRepository,
                chatGroupRepository,
                userRepository,
                doctorVerificationRepository,
                doctorCredentialPolicy,
                notificationService
        );
    }

    private void login(User user) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                user.getEmail(), "n/a", AuthorityUtils.NO_AUTHORITIES));
        lenient().when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
    }

    private static User user(Long id, Role role) {
        User user = User.builder()
                .email("user" + id + "@example.test")
                .passwordHash("hashed")
                .fullName("User " + id)
                .role(role)
                .isActive(true)
                .build();
        user.setId(id);
        return user;
    }

    private static Article article(Long id, User author) {
        Article article = Article.builder().title("Title").content("Content").author(author).build();
        article.setId(id);
        return article;
    }

    private static ArticleComment articleComment(Long id, Article article, User author, ArticleComment parent) {
        ArticleComment comment = ArticleComment.builder()
                .article(article)
                .author(author)
                .content("Comment " + id)
                .parent(parent)
                .build();
        comment.setId(id);
        return comment;
    }

    private static CreateArticleRequest draft(String title, String content) {
        CreateArticleRequest request = new CreateArticleRequest();
        request.setTitle(title);
        request.setContent(content);
        return request;
    }

    private static CreateArticleCommentRequest comment(String content, Long parentId) {
        CreateArticleCommentRequest request = new CreateArticleCommentRequest();
        request.setContent(content);
        request.setParentCommentId(parentId);
        return request;
    }

    private static ReportPostRequest reason() {
        ReportPostRequest request = new ReportPostRequest();
        request.setReason("Thông tin sai lệch");
        return request;
    }
}
