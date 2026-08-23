package com.example.medicare.feature.social.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialModelsTest {

    @Test
    fun reactionModelMatchesBackendResponse() {
        val reaction = Reaction(
            postId = 101L,
            likedByMe = true,
            likeCount = 15L
        )

        assertEquals(101L, reaction.postId)
        assertTrue(reaction.likedByMe)
        assertEquals(15L, reaction.likeCount)
    }

    @Test
    fun reactionModelDefaultValues() {
        val reaction = Reaction(postId = 202L)

        assertEquals(202L, reaction.postId)
        assertFalse(reaction.likedByMe)
        assertEquals(0L, reaction.likeCount)
    }
}
