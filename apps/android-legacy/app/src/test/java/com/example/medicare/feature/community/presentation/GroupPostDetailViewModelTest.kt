package com.example.medicare.feature.community.presentation

import com.example.medicare.core.data.network.ApiResponse
import com.example.medicare.core.data.network.MediaApi
import com.example.medicare.core.data.network.MediaUploadResponse
import com.example.medicare.core.data.network.userMessage
import com.example.medicare.core.data.storage.SecureSessionManager
import com.example.medicare.core.data.storage.SessionEvent
import com.example.medicare.core.data.storage.SessionGeneration
import com.example.medicare.feature.chat.domain.model.ChatGroup
import com.example.medicare.feature.chat.domain.model.ChatGroupPreview
import com.example.medicare.feature.community.data.remote.CommunityApi
import com.example.medicare.feature.community.data.remote.ReportPostRequest
import com.example.medicare.feature.community.data.repository.CommunityRepository
import com.example.medicare.feature.community.domain.model.Article
import com.example.medicare.feature.community.domain.model.ArticleComment
import com.example.medicare.feature.community.domain.model.ArticleLikeResponse
import com.example.medicare.feature.community.domain.model.CreateArticleRequest
import com.example.medicare.feature.community.domain.model.CreateGroupPostCommentRequest
import com.example.medicare.feature.community.domain.model.CreateGroupPostRequest
import com.example.medicare.feature.community.domain.model.GroupGovernanceAuditEntry
import com.example.medicare.feature.community.domain.model.GroupMember
import com.example.medicare.feature.community.domain.model.GroupPost
import com.example.medicare.feature.community.domain.model.GroupPostComment
import com.example.medicare.feature.community.domain.model.GroupPostInteractionResponse
import com.example.medicare.feature.community.domain.model.PageResponse
import com.example.medicare.feature.community.domain.model.UpdateGroupRoleRequest
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class GroupPostDetailViewModelTest {

    @Test
    fun applyGroupPostLikeResult_updatesOnlyMatchingPostWithServerValues() {
        val matching = GroupPost(id = 7L, socialGroupId = 3L, content = "Post")
        val other = GroupPost(id = 8L, socialGroupId = 3L, content = "Other")

        val updated = applyGroupPostLikeResult(
            posts = listOf(matching, other),
            interaction = GroupPostInteractionResponse(
                postId = 7L,
                likedByMe = true,
                likeCount = 42L,
            ),
        )

        assertEquals(true, updated[0].likedByMe)
        assertEquals(42L, updated[0].likeCount)
        assertEquals(other, updated[1])
    }

    @Test
    fun applyGroupPostLikeResult_keepsListWhenServerReferencesUnknownPost() {
        val post = GroupPost(id = 7L, socialGroupId = 3L, content = "Post")

        assertEquals(
            listOf(post),
            applyGroupPostLikeResult(listOf(post), GroupPostInteractionResponse(99L, true, 1L)),
        )
    }

    @Test
    fun groupPostError_userMessage_masksIOExceptionWithUrl() {
        val fallback = "Đã có lỗi xảy ra"
        val ioExceptionWithUrl = IOException("Failed to connect to http://api.medicare.com/v1/communities/1/posts")
        val resultMessage = ioExceptionWithUrl.userMessage(fallback)
        assertEquals("Đã có lỗi xảy ra", resultMessage)
    }

    @Test
    fun groupPostError_userMessage_preservesShortDomainError() {
        val fallback = "Không thể duyệt bài viết"
        val domainException = IllegalStateException("Bài viết đã bị hủy")
        val resultMessage = domainException.userMessage(fallback)
        assertEquals("Bài viết đã bị hủy", resultMessage)
    }

    @Test
    fun rapidTabSwitch_ignoresStalePostResponseAndLoadingState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val approvedGate = CompletableDeferred<Response<ApiResponse<PageResponse<GroupPost>>>>()
            val myPostsGate = CompletableDeferred<Response<ApiResponse<PageResponse<GroupPost>>>>()
            val approvedPost = GroupPost(id = 10L, socialGroupId = 1L, content = "Approved")
            val myPost = GroupPost(id = 20L, socialGroupId = 1L, content = "My post")
            val api = FakeCommunityApi().apply {
                postsHandler = { approvedGate.await() }
                myPostsHandler = { myPostsGate.await() }
            }
            val repository = CommunityRepository(api, FakeMediaApi())
            val viewModel = GroupPostDetailViewModel(1L, repository, createFakeSecureSessionManager())

            testScheduler.runCurrent()
            assertTrue(viewModel.uiState.value.isLoading)

            viewModel.setTab(GroupPostTab.MY_POSTS)
            testScheduler.runCurrent()
            assertEquals(GroupPostTab.MY_POSTS, viewModel.uiState.value.activeTab)
            assertTrue(viewModel.uiState.value.isLoading)

            approvedGate.complete(
                Response.success(ApiResponse(true, PageResponse(listOf(approvedPost), 0, 10, 1, 1, true), "ok"))
            )
            testScheduler.runCurrent()

            assertTrue(viewModel.uiState.value.isLoading)
            assertTrue(viewModel.uiState.value.approvedPosts.isEmpty())

            myPostsGate.complete(
                Response.success(ApiResponse(true, PageResponse(listOf(myPost), 0, 10, 1, 1, true), "ok"))
            )
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isLoading)
            assertEquals(listOf(myPost), viewModel.uiState.value.myPosts)
            assertTrue(viewModel.uiState.value.approvedPosts.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun clearTransientMessage_preservesPostLoadError() {
        val state = GroupPostDetailState(
            postLoadError = "Đã có lỗi xảy ra",
            error = "Không thể báo cáo bài viết",
            message = "Đã gửi báo cáo",
        )

        val clearedState = state.copy(error = null, message = null)

        assertEquals("Đã có lỗi xảy ra", clearedState.postLoadError)
        assertEquals(null, clearedState.error)
        assertEquals(null, clearedState.message)
    }

    @Test
    fun manageGroupVisibility_evaluatesCanManageMembersOrIsModerator() {
        val defaultState = GroupPostDetailState()
        assertEquals(false, defaultState.canManageMembers || defaultState.isModerator)

        val moderatorState = GroupPostDetailState(isModerator = true, canManageMembers = false)
        assertEquals(true, moderatorState.canManageMembers || moderatorState.isModerator)

        val managerState = GroupPostDetailState(isModerator = false, canManageMembers = true)
        assertEquals(true, managerState.canManageMembers || managerState.isModerator)

        val nonAuthorizedState = GroupPostDetailState(isModerator = false, canManageMembers = false)
        assertEquals(false, nonAuthorizedState.canManageMembers || nonAuthorizedState.isModerator)
    }

    @Test
    fun second_submitComment_while_first_is_pending_invokes_repository_once() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val completable = CompletableDeferred<Response<ApiResponse<GroupPostComment>>>()
            val api = FakeCommunityApi().apply {
                createCommentCompletable = completable
            }
            val repository = CommunityRepository(api, FakeMediaApi())
            val sessionManager = createFakeSecureSessionManager()
            val viewModel = GroupPostDetailViewModel(groupId = 1L, communityRepository = repository, secureSessionManager = sessionManager)

            viewModel.openCommentSheet(postId = 10L)
            testScheduler.runCurrent()

            viewModel.submitComment("Comment 1")
            viewModel.submitComment("Comment 2")

            assertEquals(true, viewModel.uiState.value.isSubmittingComment)
            testScheduler.runCurrent()
            assertEquals(1, api.createCommentCallCount)

            completable.complete(
                Response.success(
                    ApiResponse(
                        success = true,
                        data = GroupPostComment(id = 1L, groupPostId = 10L, content = "Comment 1"),
                        message = "ok"
                    )
                )
            )
            advanceUntilIdle()

            assertEquals(1, api.createCommentCallCount)
            assertEquals(false, viewModel.uiState.value.isSubmittingComment)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun submitComment_flag_resets_on_success_and_failure() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeCommunityApi()
            val repository = CommunityRepository(api, FakeMediaApi())
            val sessionManager = createFakeSecureSessionManager()
            val viewModel = GroupPostDetailViewModel(groupId = 1L, communityRepository = repository, secureSessionManager = sessionManager)

            viewModel.openCommentSheet(postId = 10L)

            viewModel.submitComment("Success comment")
            advanceUntilIdle()
            assertEquals(false, viewModel.uiState.value.isSubmittingComment)

            api.createCommentResult = Response.error(400, "Bad Request".toResponseBody("application/json".toMediaTypeOrNull()))
            viewModel.submitComment("Fail comment")
            advanceUntilIdle()
            assertEquals(false, viewModel.uiState.value.isSubmittingComment)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun second_updatePost_for_same_post_while_pending_invokes_repository_once() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val completable = CompletableDeferred<Response<ApiResponse<GroupPost>>>()
            val api = FakeCommunityApi().apply {
                updatePostCompletable = completable
            }
            val repository = CommunityRepository(api, FakeMediaApi())
            val sessionManager = createFakeSecureSessionManager()
            val viewModel = GroupPostDetailViewModel(groupId = 1L, communityRepository = repository, secureSessionManager = sessionManager)
            testScheduler.runCurrent()

            viewModel.updatePost(postId = 20L, title = "Title", content = "Content 1", tags = "tag")
            viewModel.updatePost(postId = 20L, title = "Title", content = "Content 2", tags = "tag")

            assertTrue(viewModel.uiState.value.inFlightEditPostIds.contains(20L))
            testScheduler.runCurrent()
            assertEquals(1, api.updatePostCallCount)

            completable.complete(
                Response.success(
                    ApiResponse(
                        success = true,
                        data = GroupPost(id = 20L, socialGroupId = 1L, title = "Title", content = "Content 1"),
                        message = "ok"
                    )
                )
            )
            advanceUntilIdle()

            assertEquals(1, api.updatePostCallCount)
            assertFalse(viewModel.uiState.value.inFlightEditPostIds.contains(20L))
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun updatePost_guard_resets_on_success_and_failure() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeCommunityApi()
            val repository = CommunityRepository(api, FakeMediaApi())
            val sessionManager = createFakeSecureSessionManager()
            val viewModel = GroupPostDetailViewModel(groupId = 1L, communityRepository = repository, secureSessionManager = sessionManager)

            viewModel.updatePost(postId = 30L, title = "Title 1", content = "Content 1", tags = null)
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.inFlightEditPostIds.contains(30L))

            api.updatePostResult = Response.error(500, "Error".toResponseBody("application/json".toMediaTypeOrNull()))
            viewModel.updatePost(postId = 30L, title = "Title 2", content = "Content 2", tags = null)
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.inFlightEditPostIds.contains(30L))
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun no_stale_comment_is_inserted_into_a_different_selected_post() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val completable = CompletableDeferred<Response<ApiResponse<GroupPostComment>>>()
            val api = FakeCommunityApi().apply {
                createCommentCompletable = completable
            }
            val repository = CommunityRepository(api, FakeMediaApi())
            val sessionManager = createFakeSecureSessionManager()
            val viewModel = GroupPostDetailViewModel(groupId = 1L, communityRepository = repository, secureSessionManager = sessionManager)

            viewModel.openCommentSheet(postId = 10L)
            testScheduler.runCurrent()

            viewModel.submitComment("Comment for post 10")

            viewModel.openCommentSheet(postId = 99L)
            testScheduler.runCurrent()

            val comment10 = GroupPostComment(id = 500L, groupPostId = 10L, content = "Comment for post 10", authorName = "Alice")
            completable.complete(
                Response.success(ApiResponse(success = true, data = comment10, message = "ok"))
            )
            advanceUntilIdle()

            val currentComments = viewModel.uiState.value.commentsList
            assertFalse(currentComments.any { it.id == 500L })
        } finally {
            Dispatchers.resetMain()
        }
    }


    @Test
    fun openingAnotherPost_ignoresStaleCommentsResponse() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val staleResponse = CompletableDeferred<Response<ApiResponse<PageResponse<GroupPostComment>>>>()
            val currentComment = GroupPostComment(
                id = 900L,
                groupPostId = 99L,
                content = "Bình luận bài hiện tại",
                authorName = "Current"
            )
            val api = FakeCommunityApi().apply {
                commentsHandler = { postId ->
                    if (postId == 10L) staleResponse.await()
                    else Response.success(
                        ApiResponse(
                            success = true,
                            data = PageResponse(listOf(currentComment), 0, 10, 1, 1, true),
                            message = "ok"
                        )
                    )
                }
            }
            val repository = CommunityRepository(api, FakeMediaApi())
            val viewModel = GroupPostDetailViewModel(
                groupId = 1L,
                communityRepository = repository,
                secureSessionManager = createFakeSecureSessionManager()
            )

            viewModel.openCommentSheet(10L)
            testScheduler.runCurrent()
            viewModel.openCommentSheet(99L)
            advanceUntilIdle()

            assertEquals(listOf(900L), viewModel.uiState.value.commentsList.map { it.id })

            staleResponse.complete(
                Response.success(
                    ApiResponse(
                        success = true,
                        data = PageResponse(
                            listOf(GroupPostComment(id = 901L, groupPostId = 10L, content = "Cũ")),
                            0,
                            10,
                            1,
                            1,
                            true
                        ),
                        message = "ok"
                    )
                )
            )
            advanceUntilIdle()

            assertEquals(listOf(900L), viewModel.uiState.value.commentsList.map { it.id })
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun rapid_duplicateLike_forSamePost_invokesRepositoryOnce() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val post = GroupPost(id = 10L, socialGroupId = 1L, likeCount = 2L, content = "Post")
            val completable = CompletableDeferred<Response<ApiResponse<GroupPostInteractionResponse>>>()
            val api = FakeCommunityApi().apply {
                postsResult = Response.success(
                    ApiResponse(true, PageResponse(listOf(post), 0, 10, 1, 1, true), "ok")
                )
                likeGroupPostCompletable = completable
            }
            val repository = CommunityRepository(api, FakeMediaApi())
            val viewModel = GroupPostDetailViewModel(
                groupId = 1L,
                communityRepository = repository,
                secureSessionManager = createFakeSecureSessionManager(),
            )
            advanceUntilIdle()

            viewModel.toggleLike(10L)
            viewModel.toggleLike(10L)
            testScheduler.runCurrent()

            assertEquals(1, api.likeGroupPostCallCount)
            assertTrue(viewModel.uiState.value.inFlightLikePostIds.contains(10L))
            assertEquals(3L, viewModel.uiState.value.approvedPosts.single().likeCount)
            assertTrue(viewModel.uiState.value.approvedPosts.single().likedByMe)

            completable.complete(
                Response.success(
                    ApiResponse(true, GroupPostInteractionResponse(10L, true, 5L), "ok")
                )
            )
            advanceUntilIdle()

            assertEquals(1, api.likeGroupPostCallCount)
            assertFalse(viewModel.uiState.value.inFlightLikePostIds.contains(10L))
            assertEquals(5L, viewModel.uiState.value.approvedPosts.single().likeCount)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun failedLike_rollsBackWithoutReloadingPosts() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val post = GroupPost(id = 10L, socialGroupId = 1L, likeCount = 2L, content = "Post")
            val api = FakeCommunityApi().apply {
                postsResult = Response.success(
                    ApiResponse(true, PageResponse(listOf(post), 0, 10, 1, 1, true), "ok")
                )
                likeGroupPostResult = Response.error(
                    500,
                    "failure".toResponseBody("text/plain".toMediaTypeOrNull()),
                )
            }
            val repository = CommunityRepository(api, FakeMediaApi())
            val viewModel = GroupPostDetailViewModel(
                groupId = 1L,
                communityRepository = repository,
                secureSessionManager = createFakeSecureSessionManager(),
            )
            advanceUntilIdle()
            val postsCallsBeforeLike = api.postsCallCount

            viewModel.toggleLike(10L)
            advanceUntilIdle()

            assertEquals(1, api.likeGroupPostCallCount)
            assertEquals(postsCallsBeforeLike, api.postsCallCount)
            assertFalse(viewModel.uiState.value.inFlightLikePostIds.contains(10L))
            assertEquals(2L, viewModel.uiState.value.approvedPosts.single().likeCount)
            assertFalse(viewModel.uiState.value.approvedPosts.single().likedByMe)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun rapid_duplicateDelete_forSamePost_invokesRepositoryOnce() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeCommunityApi()
            val repository = CommunityRepository(api, FakeMediaApi())
            val viewModel = GroupPostDetailViewModel(1L, repository, createFakeSecureSessionManager())

            viewModel.deletePost(10L)
            viewModel.deletePost(10L)
            testScheduler.runCurrent()

            assertEquals(1, api.deletePostCallCount)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun rapid_duplicateKick_forMember_invokesRepositoryOnce() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeCommunityApi()
            val repository = CommunityRepository(api, FakeMediaApi())
            val viewModel = GroupPostDetailViewModel(1L, repository, createFakeSecureSessionManager())

            viewModel.kickMember(7L)
            viewModel.kickMember(7L)
            testScheduler.runCurrent()

            assertEquals(1, api.kickMemberCallCount)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun rapid_duplicateLeave_invokesRepositoryOnce_andReleasesGuard() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val leaveCompletable = CompletableDeferred<Response<ApiResponse<Unit>>>()
            val api = FakeCommunityApi().apply {
                this.leaveCompletable = leaveCompletable
            }
            val repository = CommunityRepository(api, FakeMediaApi())
            val viewModel = GroupPostDetailViewModel(1L, repository, createFakeSecureSessionManager())

            viewModel.leaveGroup {}
            viewModel.leaveGroup {}
            testScheduler.runCurrent()

            assertEquals(1, api.leaveCallCount)
            assertTrue(viewModel.uiState.value.isLeavingGroup)

            leaveCompletable.complete(Response.success(ApiResponse(true, Unit, "ok")))
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isLeavingGroup)
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun reopeningMembersSheet_ignoresStaleResponse() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val staleGate = CompletableDeferred<Response<ApiResponse<List<GroupMember>>>>()
            var memberRequestCount = 0
            val freshMember = GroupMember(22L, "Fresh member", null, "MEMBER", "2026-09-04T00:00:00Z")
            val api = FakeCommunityApi().apply {
                membersHandler = {
                    memberRequestCount++
                    if (memberRequestCount == 1) {
                        staleGate.await()
                    } else {
                        Response.success(ApiResponse(true, listOf(freshMember), "ok"))
                    }
                }
            }
            val viewModel = GroupPostDetailViewModel(1L, CommunityRepository(api, FakeMediaApi()), createFakeSecureSessionManager())

            viewModel.openMembersSheet()
            testScheduler.runCurrent()
            viewModel.openMembersSheet()
            advanceUntilIdle()

            assertEquals(listOf(freshMember), viewModel.uiState.value.members)

            staleGate.complete(
                Response.success(
                    ApiResponse(true, listOf(GroupMember(11L, "Stale member", null, "MEMBER", "2026-09-03T00:00:00Z")), "ok")
                )
            )
            advanceUntilIdle()

            assertEquals(listOf(freshMember), viewModel.uiState.value.members)
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun invalidMemberRole_isRejectedBeforeRepositoryCall() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeCommunityApi()
            val repository = CommunityRepository(api, FakeMediaApi())
            val viewModel = GroupPostDetailViewModel(1L, repository, createFakeSecureSessionManager())

            viewModel.updateMemberRole(userId = 7L, role = "OWNER")
            advanceUntilIdle()

            assertEquals(0, api.updateMemberRoleCallCount)
            assertEquals("Vai trò thành viên không hợp lệ", viewModel.uiState.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }
    @Test
    fun invalidIds_areRejectedBeforeRepositoryCalls() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = FakeCommunityApi()
            val viewModel = GroupPostDetailViewModel(1L, CommunityRepository(api, FakeMediaApi()), createFakeSecureSessionManager())
            advanceUntilIdle()

            viewModel.approvePost(0L)
            viewModel.rejectPost(0L, "reason")
            viewModel.deletePost(0L)
            viewModel.reportPost(0L, "reason")
            viewModel.toggleLike(0L)
            viewModel.openCommentSheet(0L)
            viewModel.kickMember(0L)
            viewModel.updateMemberRole(0L, "MEMBER")
            advanceUntilIdle()

            assertEquals(0, api.approvePostCallCount)
            assertEquals(0, api.rejectPostCallCount)
            assertEquals(0, api.deletePostCallCount)
            assertEquals(0, api.reportPostCallCount)
            assertEquals(0, api.likeGroupPostCallCount)
            assertEquals(0, api.kickMemberCallCount)
            assertEquals(0, api.updateMemberRoleCallCount)
            assertEquals("Thành viên không hợp lệ", viewModel.uiState.value.error)
            assertFalse(viewModel.uiState.value.isCommentSheetVisible)
        } finally {
            Dispatchers.resetMain()
        }
    }
}

internal class FakeCommunityApi : CommunityApi {
    var createCommentCallCount = 0
    var updatePostCallCount = 0
    var likeGroupPostCallCount = 0
    var postsCallCount = 0
    var deletePostCallCount = 0
    var kickMemberCallCount = 0
    var leaveCallCount = 0
    var myGroupsCallCount = 0
    var myGroupsPageCallCount = 0
    var joinCallCount = 0
    var approvePostCallCount = 0
    var rejectPostCallCount = 0
    var reportPostCallCount = 0
    var updateMemberRoleCallCount = 0

    var createCommentCompletable: CompletableDeferred<Response<ApiResponse<GroupPostComment>>>? = null
    var createCommentResult: Response<ApiResponse<GroupPostComment>>? = null

    var updatePostCompletable: CompletableDeferred<Response<ApiResponse<GroupPost>>>? = null
    var updatePostResult: Response<ApiResponse<GroupPost>>? = null

    var postsResult: Response<ApiResponse<PageResponse<GroupPost>>> =
        Response.success(ApiResponse(true, PageResponse(emptyList(), 0, 10, 0, 0, true), "ok"))
    var postsHandler: (suspend (Long) -> Response<ApiResponse<PageResponse<GroupPost>>>)? = null
    var myPostsHandler: (suspend (Long) -> Response<ApiResponse<PageResponse<GroupPost>>>)? = null

    var likeGroupPostCompletable: CompletableDeferred<Response<ApiResponse<GroupPostInteractionResponse>>>? = null
    var likeGroupPostResult: Response<ApiResponse<GroupPostInteractionResponse>>? = null
    var commentsHandler: (suspend (Long) -> Response<ApiResponse<PageResponse<GroupPostComment>>>)? = null
    var membersHandler: (suspend (Long) -> Response<ApiResponse<List<GroupMember>>>)? = null
    var leaveCompletable: CompletableDeferred<Response<ApiResponse<Unit>>>? = null
    var myGroupsHandler: (suspend (String?) -> Response<ApiResponse<List<ChatGroup>>>)? = null
    var myGroupsPageHandler: (suspend (String?, Int, Int) -> Response<ApiResponse<PageResponse<ChatGroup>>>)? = null
    var discoverGroupsPageHandler: (suspend (String?, Int, Int) -> Response<ApiResponse<PageResponse<ChatGroup>>>)? = null
    var joinHandler: (suspend (Long) -> Response<ApiResponse<ChatGroupPreview>>)? = null

    override suspend fun myGroups(search: String?): Response<ApiResponse<List<ChatGroup>>> {
        myGroupsCallCount++
        myGroupsHandler?.let { return it(search) }
        return Response.success(ApiResponse(true, emptyList(), "ok"))
    }

    override suspend fun myGroupsPage(
        search: String?,
        page: Int,
        size: Int
    ): Response<ApiResponse<PageResponse<ChatGroup>>> {
        myGroupsPageCallCount++
        myGroupsPageHandler?.let { return it(search, page, size) }
        return Response.success(ApiResponse(true, PageResponse(emptyList(), page, size, 0, 0, true), "ok"))
    }

    override suspend fun discoverGroups(search: String?): Response<ApiResponse<List<ChatGroup>>> =
        Response.success(ApiResponse(true, emptyList(), "ok"))

    override suspend fun discoverGroupsPage(
        search: String?,
        page: Int,
        size: Int
    ): Response<ApiResponse<PageResponse<ChatGroup>>> {
        discoverGroupsPageHandler?.let { return it(search, page, size) }
        return Response.success(ApiResponse(true, PageResponse(emptyList(), page, size, 0, 0, true), "ok"))
    }

    override suspend fun preview(id: Long): Response<ApiResponse<ChatGroupPreview>> =
        Response.success(ApiResponse(true, ChatGroupPreview(id = id, name = "Group", myRole = "MEMBER", joined = true), "ok"))

    override suspend fun join(id: Long): Response<ApiResponse<ChatGroupPreview>> {
        joinCallCount++
        joinHandler?.let { return it(id) }
        return Response.success(ApiResponse(true, ChatGroupPreview(id = id, name = "Group"), "ok"))
    }

    override suspend fun posts(id: Long, page: Int, size: Int): Response<ApiResponse<PageResponse<GroupPost>>> {
        postsHandler?.let { return it(id) }
        return postsResult.also { postsCallCount++ }
    }

    override suspend fun myPosts(id: Long, page: Int, size: Int): Response<ApiResponse<PageResponse<GroupPost>>> {
        myPostsHandler?.let { return it(id) }
        return Response.success(ApiResponse(true, PageResponse(emptyList(), page, size, 0, 0, true), "ok"))
    }

    override suspend fun pendingPosts(id: Long, page: Int, size: Int): Response<ApiResponse<PageResponse<GroupPost>>> =
        Response.success(ApiResponse(true, PageResponse(emptyList(), page, size, 0, 0, true), "ok"))

    override suspend fun approvePost(id: Long): Response<ApiResponse<Unit>> =
        Response.success(ApiResponse(true, Unit, "ok")).also { approvePostCallCount++ }

    override suspend fun rejectPost(id: Long, reason: String): Response<ApiResponse<Unit>> =
        Response.success(ApiResponse(true, Unit, "ok")).also { rejectPostCallCount++ }

    override suspend fun sendPost(id: Long, request: CreateGroupPostRequest): Response<ApiResponse<GroupPost>> =
        Response.success(ApiResponse(true, GroupPost(id = 1L, socialGroupId = id, content = request.content), "ok"))

    override suspend fun likeGroupPost(id: Long): Response<ApiResponse<GroupPostInteractionResponse>> {
        likeGroupPostCallCount++
        likeGroupPostCompletable?.let { return it.await() }
        return likeGroupPostResult
            ?: Response.success(ApiResponse(true, GroupPostInteractionResponse(id, true, 1L), "ok"))
    }

    override suspend fun getGroupPostComments(id: Long): Response<ApiResponse<PageResponse<GroupPostComment>>> {
        commentsHandler?.let { return it(id) }
        return Response.success(ApiResponse(true, PageResponse(emptyList(), 0, 10, 0, 0, true), "ok"))
    }

    override suspend fun getGroupPostCommentsPage(
        id: Long,
        page: Int,
        size: Int
    ): Response<ApiResponse<PageResponse<GroupPostComment>>> {
        if (page == 0) return getGroupPostComments(id)
        return Response.success(ApiResponse(true, PageResponse(emptyList(), page, size, 0, 0, true), "ok"))
    }

    override suspend fun createGroupPostComment(
        id: Long,
        request: CreateGroupPostCommentRequest
    ): Response<ApiResponse<GroupPostComment>> {
        createCommentCallCount++
        createCommentCompletable?.let { return it.await() }
        return createCommentResult ?: Response.success(
            ApiResponse(
                success = true,
                data = GroupPostComment(id = 101L, groupPostId = id, content = request.content, authorName = "Test"),
                message = "ok"
            )
        )
    }

    override suspend fun getArticles(): Response<ApiResponse<List<Article>>> =
        Response.success(ApiResponse(true, emptyList(), "ok"))

    override suspend fun createArticle(request: CreateArticleRequest): Response<ApiResponse<Article>> =
        Response.success(ApiResponse(true, Article(id = 1L, title = request.title, content = request.content), "ok"))

    override suspend fun toggleArticleLike(id: Long): Response<ApiResponse<ArticleLikeResponse>> =
        Response.success(ApiResponse(true, ArticleLikeResponse(id, true, 1L), "ok"))

    override suspend fun getArticleComments(id: Long): Response<ApiResponse<List<ArticleComment>>> =
        Response.success(ApiResponse(true, emptyList(), "ok"))

    override suspend fun getArticlesPage(
        page: Int,
        size: Int
    ): Response<ApiResponse<PageResponse<Article>>> =
        Response.success(ApiResponse(true, PageResponse(emptyList(), page, size, 0, 0, true), "ok"))

    override suspend fun getArticleCommentsPage(
        id: Long,
        page: Int,
        size: Int
    ): Response<ApiResponse<PageResponse<ArticleComment>>> =
        Response.success(ApiResponse(true, PageResponse(emptyList(), page, size, 0, 0, true), "ok"))

    override suspend fun createArticleComment(id: Long, request: com.example.medicare.feature.community.domain.model.CreateArticleCommentRequest): Response<ApiResponse<ArticleComment>> =
        Response.success(ApiResponse(true, ArticleComment(id = 1L, articleId = id, content = request.content), "ok"))

    override suspend fun leave(id: Long): Response<ApiResponse<Unit>> {
        leaveCallCount++
        leaveCompletable?.let { return it.await() }
        return Response.success(ApiResponse(true, Unit, "ok"))
    }

    override suspend fun kickMember(id: Long, userId: Long, reason: String): Response<ApiResponse<Unit>> =
        Response.success(ApiResponse(true, Unit, "ok")).also { kickMemberCallCount++ }

    override suspend fun reportPost(id: Long, request: ReportPostRequest): Response<ApiResponse<Unit>> =
        Response.success(ApiResponse(true, Unit, "ok")).also { reportPostCallCount++ }

    override suspend fun createGroupRequest(request: com.example.medicare.feature.community.domain.model.CreateGroupCreationRequest): Response<ApiResponse<com.example.medicare.feature.community.domain.model.GroupCreationRequest>> =
        throw UnsupportedOperationException("Not implemented")

    override suspend fun getMyGroupRequests(): Response<ApiResponse<List<com.example.medicare.feature.community.domain.model.GroupCreationRequest>>> =
        Response.success(ApiResponse(true, emptyList(), "ok"))

    override suspend fun getMyGroupRequestsPage(
        page: Int,
        size: Int
    ): Response<ApiResponse<PageResponse<com.example.medicare.feature.community.domain.model.GroupCreationRequest>>> =
        Response.success(ApiResponse(true, PageResponse(emptyList(), page, size, 0, 0, true), "ok"))

    override suspend fun getAdminGroupRequests(): Response<ApiResponse<List<com.example.medicare.feature.community.domain.model.GroupCreationRequest>>> =
        Response.success(ApiResponse(true, emptyList(), "ok"))

    override suspend fun getAdminGroupRequestsPage(
        page: Int,
        size: Int
    ): Response<ApiResponse<PageResponse<com.example.medicare.feature.community.domain.model.GroupCreationRequest>>> =
        Response.success(ApiResponse(true, PageResponse(emptyList(), page, size, 0, 0, true), "ok"))

    override suspend fun approveGroupRequest(id: Long): Response<ApiResponse<Unit>> =
        Response.success(ApiResponse(true, Unit, "ok"))

    override suspend fun rejectGroupRequest(id: Long, reason: String): Response<ApiResponse<Unit>> =
        Response.success(ApiResponse(true, Unit, "ok"))

    override suspend fun getMembers(id: Long): Response<ApiResponse<List<GroupMember>>> {
        membersHandler?.let { return it(id) }
        return Response.success(ApiResponse(true, emptyList(), "ok"))
    }

    override suspend fun getMembersPage(
        id: Long,
        page: Int,
        size: Int
    ): Response<ApiResponse<PageResponse<GroupMember>>> {
        if (page == 0) {
            membersHandler?.let { response ->
                val members = response(id).body()?.data.orEmpty()
                return Response.success(
                    ApiResponse(
                        true,
                        PageResponse(members, 0, size, members.size.toLong(), 1, true),
                        "ok"
                    )
                )
            }
        }
        return Response.success(ApiResponse(true, PageResponse(emptyList(), page, size, 0, 0, true), "ok"))
    }

    override suspend fun getGovernanceAuditLogs(id: Long): Response<ApiResponse<List<GroupGovernanceAuditEntry>>> =
        Response.success(ApiResponse(true, emptyList(), "ok"))

    override suspend fun getGovernanceAuditLogsPage(
        id: Long,
        page: Int,
        size: Int
    ): Response<ApiResponse<PageResponse<GroupGovernanceAuditEntry>>> =
        Response.success(ApiResponse(true, PageResponse(emptyList(), page, size, 0, 0, true), "ok"))

    override suspend fun freezeGroup(id: Long, reason: String): Response<ApiResponse<Unit>> =
        Response.success(ApiResponse(true, Unit, "ok"))

    override suspend fun unfreezeGroup(id: Long, reason: String): Response<ApiResponse<Unit>> =
        Response.success(ApiResponse(true, Unit, "ok"))

    override suspend fun updateMemberRole(id: Long, userId: Long, request: UpdateGroupRoleRequest): Response<ApiResponse<Unit>> =
        Response.success(ApiResponse(true, Unit, "ok")).also { updateMemberRoleCallCount++ }

    override suspend fun groupMessages(id: Long, page: Int, size: Int): Response<ApiResponse<PageResponse<com.example.medicare.feature.community.data.remote.ChatMessageResponseDto>>> =
        Response.success(ApiResponse(true, PageResponse(emptyList(), page, size, 0, 0, true), "ok"))

    override suspend fun sendGroupMessage(id: Long, request: com.example.medicare.feature.community.data.remote.SendGroupMessageRequest): Response<ApiResponse<com.example.medicare.feature.community.data.remote.ChatMessageResponseDto>> =
        throw UnsupportedOperationException("Not implemented")

    override suspend fun reportGroupMessage(id: Long, request: ReportPostRequest): Response<ApiResponse<Unit>> =
        Response.success(ApiResponse(true, Unit, "ok"))

    override suspend fun updatePost(id: Long, request: CreateGroupPostRequest): Response<ApiResponse<GroupPost>> {
        updatePostCallCount++
        updatePostCompletable?.let { return it.await() }
        return updatePostResult ?: Response.success(
            ApiResponse(
                success = true,
                data = GroupPost(id = id, socialGroupId = 1L, title = request.title ?: "", content = request.content),
                message = "ok"
            )
        )
    }

    override suspend fun deletePost(id: Long): Response<ApiResponse<Unit>> =
        Response.success(ApiResponse(true, Unit, "ok")).also { deletePostCallCount++ }
}

internal class FakeMediaApi : MediaApi {
    override suspend fun upload(
        file: MultipartBody.Part,
        category: String?
    ): Response<ApiResponse<MediaUploadResponse>> {
        return Response.success(
            ApiResponse(true, MediaUploadResponse("file", "image/jpeg", 100, "http://media/file"), "ok")
        )
    }
}

private fun createFakeSecureSessionManager(): SecureSessionManager {
    val unsafeField = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe")
    unsafeField.isAccessible = true
    val unsafe = unsafeField.get(null) as sun.misc.Unsafe
    val sessionManager = unsafe.allocateInstance(SecureSessionManager::class.java) as SecureSessionManager

    val storage = mutableMapOf<String, Any?>()

    val fakeEditor = java.lang.reflect.Proxy.newProxyInstance(
        android.content.SharedPreferences.Editor::class.java.classLoader,
        arrayOf(android.content.SharedPreferences.Editor::class.java)
    ) { proxy, method, args ->
        when (method?.name) {
            "putString", "putLong", "putBoolean", "putInt", "putFloat", "putStringSet" -> {
                if (args != null && args.size >= 2 && args[0] is String) {
                    storage[args[0] as String] = args[1]
                }
                proxy
            }
            "remove" -> {
                if (args != null && args.size >= 1 && args[0] is String) {
                    storage.remove(args[0] as String)
                }
                proxy
            }
            "clear" -> {
                storage.clear()
                proxy
            }
            "apply", "commit" -> null
            else -> proxy
        }
    } as android.content.SharedPreferences.Editor

    @Suppress("UNCHECKED_CAST")
    val fakePrefs = java.lang.reflect.Proxy.newProxyInstance(
        android.content.SharedPreferences.Editor::class.java.classLoader,
        arrayOf(android.content.SharedPreferences::class.java)
    ) { _, method, args ->
        when (method?.name) {
            "getString" -> storage[args[0] as String] as? String ?: args[1]
            "getLong" -> storage[args[0] as String] as? Long ?: args[1]
            "getBoolean" -> storage[args[0] as String] as? Boolean ?: args[1]
            "getInt" -> storage[args[0] as String] as? Int ?: args[1]
            "getFloat" -> storage[args[0] as String] as? Float ?: args[1]
            "getStringSet" -> storage[args[0] as String] as? Set<String> ?: args[1]
            "contains" -> storage.containsKey(args[0] as String)
            "edit" -> fakeEditor
            else -> null
        }
    } as android.content.SharedPreferences

    fun setField(name: String, value: Any?) {
        val field = SecureSessionManager::class.java.getDeclaredField(name)
        field.isAccessible = true
        field.set(sessionManager, value)
    }

    setField("encryptedPrefs", fakePrefs)
    setField("sessionGeneration", SessionGeneration())
    setField("_tokenFlow", MutableStateFlow<String?>(null))
    setField("tokenFlow", MutableStateFlow<String?>(null))
    setField("_refreshTokenFlow", MutableStateFlow<String?>(null))
    setField("refreshTokenFlow", MutableStateFlow<String?>(null))
    setField("_sessionEvents", MutableSharedFlow<SessionEvent>(extraBufferCapacity = 1))
    setField("sessionEvents", MutableSharedFlow<SessionEvent>(extraBufferCapacity = 1))
    setField("_familyIdFlow", MutableStateFlow<String?>(null))
    setField("familyIdFlow", MutableStateFlow<String?>(null))
    setField("_activeProfileIdFlow", MutableStateFlow<Long?>(null))
    setField("activeProfileIdFlow", MutableStateFlow<Long?>(null))
    setField("_userRoleFlow", MutableStateFlow<String?>(null))
    setField("userRoleFlow", MutableStateFlow<String?>(null))
    setField("_userEmailFlow", MutableStateFlow<String?>(null))
    setField("userEmailFlow", MutableStateFlow<String?>(null))
    setField("_userNameFlow", MutableStateFlow<String?>(null))
    setField("userNameFlow", MutableStateFlow<String?>(null))
    setField("_userAvatarFlow", MutableStateFlow<String?>(null))
    setField("userAvatarFlow", MutableStateFlow<String?>(null))

    return sessionManager
}
