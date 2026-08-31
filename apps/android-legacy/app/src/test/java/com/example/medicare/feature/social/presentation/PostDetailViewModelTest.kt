package com.example.medicare.feature.social.presentation

import androidx.paging.PagingData
import com.example.medicare.feature.social.domain.model.Comment
import com.example.medicare.feature.social.domain.model.Group
import com.example.medicare.feature.social.domain.model.PaginatedResponse
import com.example.medicare.feature.social.domain.model.Post
import com.example.medicare.feature.social.domain.model.Reaction
import com.example.medicare.feature.social.domain.model.ReactionType
import com.example.medicare.feature.social.domain.repository.SocialRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class PostDetailViewModelTest {

    private class FakeSocialRepository : SocialRepository {
        var createCommentResult: Result<Comment> = Result.success(
            Comment(
                id = 1L,
                postId = 10L,
                authorId = 100L,
                authorName = "Test User",
                content = "Test comment"
            )
        )
        var lastCreatedPostId: Long? = null
        var lastCreatedContent: String? = null
        var lastCreatedParentCommentId: Long? = null
        var createCommentCallCount = 0
        var createCommentCompletable: CompletableDeferred<Result<Comment>>? = null

        var reactToPostResult: Result<Reaction> = Result.success(Reaction(postId = 10L, likedByMe = true, likeCount = 1L))
        var lastReactedPostId: Long? = null
        var lastReactionType: ReactionType? = null

        override suspend fun getGroups(page: Int, limit: Int, search: String?): Result<PaginatedResponse<Group>> {
            return Result.success(PaginatedResponse())
        }

        override fun getGroupPosts(groupId: Long, pageSize: Int): Flow<PagingData<Post>> {
            return flowOf(PagingData.empty())
        }

        override fun getPostComments(postId: Long, parentCommentId: Long?, pageSize: Int): Flow<PagingData<Comment>> {
            return flowOf(PagingData.empty())
        }

        override suspend fun reactToPost(postId: Long, reactionType: ReactionType): Result<Reaction> {
            lastReactedPostId = postId
            lastReactionType = reactionType
            return reactToPostResult
        }

        override suspend fun createComment(postId: Long, content: String, parentCommentId: Long?): Result<Comment> {
            createCommentCallCount++
            lastCreatedPostId = postId
            lastCreatedContent = content
            lastCreatedParentCommentId = parentCommentId
            return createCommentCompletable?.await() ?: createCommentResult
        }
    }

    @Test
    fun createComment_userMessage_masksIOExceptionWithUrlAndPreservesLoadingToErrorState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSocialRepository().apply {
                createCommentResult = Result.failure(
                    IOException("Failed to connect to http://internal-api.medicare.local/v1/posts/10/comments")
                )
            }
            val viewModel = PostDetailViewModel(repository = repository, postId = 10L)

            assertEquals(CommentMutationState.Idle, viewModel.mutationState.value)

            viewModel.createComment("Nội dung bình luận")
            advanceUntilIdle()

            assertEquals(
                CommentMutationState.Error("Không thể gửi bình luận"),
                viewModel.mutationState.value
            )
            assertEquals(10L, repository.lastCreatedPostId)
            assertEquals("Nội dung bình luận", repository.lastCreatedContent)
            assertEquals(null, repository.lastCreatedParentCommentId)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun createReply_userMessage_masksIOExceptionWithUrlAndPreservesLoadingToErrorState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSocialRepository().apply {
                createCommentResult = Result.failure(
                    IOException("Failed to connect to http://internal-api.medicare.local/v1/posts/10/comments/5/reply")
                )
            }
            val viewModel = PostDetailViewModel(repository = repository, postId = 10L, parentCommentId = 5L)

            assertEquals(CommentMutationState.Idle, viewModel.mutationState.value)

            viewModel.createReply(parentCommentId = 5L, content = "Nội dung câu trả lời")
            advanceUntilIdle()

            assertEquals(
                CommentMutationState.Error("Không thể gửi câu trả lời"),
                viewModel.mutationState.value
            )
            assertEquals(10L, repository.lastCreatedPostId)
            assertEquals("Nội dung câu trả lời", repository.lastCreatedContent)
            assertEquals(5L, repository.lastCreatedParentCommentId)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun createComment_userMessage_preservesDomainError() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSocialRepository().apply {
                createCommentResult = Result.failure(
                    IllegalStateException("Nội dung bình luận không hợp lệ")
                )
            }
            val viewModel = PostDetailViewModel(repository = repository, postId = 10L)

            viewModel.createComment("Bình luận vi phạm")
            advanceUntilIdle()

            assertEquals(
                CommentMutationState.Error("Nội dung bình luận không hợp lệ"),
                viewModel.mutationState.value
            )
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun createReply_userMessage_preservesDomainError() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSocialRepository().apply {
                createCommentResult = Result.failure(
                    IllegalStateException("Câu trả lời không hợp lệ")
                )
            }
            val viewModel = PostDetailViewModel(repository = repository, postId = 10L)

            viewModel.createReply(parentCommentId = 5L, content = "Trả lời vi phạm")
            advanceUntilIdle()

            assertEquals(
                CommentMutationState.Error("Câu trả lời không hợp lệ"),
                viewModel.mutationState.value
            )
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun createComment_success_transitionsToSuccessStateAndCanClear() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val expectedComment = Comment(
                id = 100L,
                postId = 10L,
                authorId = 1L,
                authorName = "User A",
                content = "Bình luận thành công"
            )
            val repository = FakeSocialRepository().apply {
                createCommentResult = Result.success(expectedComment)
            }
            val viewModel = PostDetailViewModel(repository = repository, postId = 10L)

            viewModel.createComment("Bình luận thành công")
            advanceUntilIdle()

            assertEquals(
                CommentMutationState.Success(expectedComment),
                viewModel.mutationState.value
            )

            viewModel.clearMutationState()
            assertEquals(CommentMutationState.Idle, viewModel.mutationState.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun createComment_ignoresBlankContentWithoutCallingRepository() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = FakeSocialRepository()
            val viewModel = PostDetailViewModel(repository = repository, postId = 10L)

            viewModel.createComment("   ")
            advanceUntilIdle()

            assertEquals(0, repository.createCommentCallCount)
            assertEquals(CommentMutationState.Idle, viewModel.mutationState.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun createComment_ignoresRapidDuplicateSubmissionWhileRequestIsInFlight() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val completion = CompletableDeferred<Result<Comment>>()
            val repository = FakeSocialRepository().apply {
                createCommentCompletable = completion
            }
            val viewModel = PostDetailViewModel(repository = repository, postId = 10L)

            viewModel.createComment("Nội dung bình luận")
            viewModel.createComment("Nội dung bình luận lần hai")
            testScheduler.runCurrent()

            assertEquals(1, repository.createCommentCallCount)
            assertEquals(CommentMutationState.Loading, viewModel.mutationState.value)

            completion.complete(repository.createCommentResult)
            advanceUntilIdle()

            assertEquals(1, repository.createCommentCallCount)
            assertTrue(viewModel.mutationState.value is CommentMutationState.Success)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun reactToPost_delegatesToRepository() = runTest {
        val repository = FakeSocialRepository()
        val viewModel = PostDetailViewModel(repository = repository, postId = 42L)

        val result = viewModel.reactToPost()

        assertTrue(result.isSuccess)
        assertEquals(42L, repository.lastReactedPostId)
        assertEquals(ReactionType.LIKE, repository.lastReactionType)
    }
}
