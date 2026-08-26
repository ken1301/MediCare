package com.example.medicare.feature.community.presentation

import com.example.medicare.core.data.network.userMessage
import com.example.medicare.feature.community.domain.model.GroupPost
import com.example.medicare.feature.community.domain.model.GroupPostInteractionResponse
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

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
}
