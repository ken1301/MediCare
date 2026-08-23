package com.example.medicare.feature.community.presentation

import com.example.medicare.feature.community.domain.model.GroupPost
import com.example.medicare.feature.community.domain.model.GroupPostInteractionResponse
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
}
