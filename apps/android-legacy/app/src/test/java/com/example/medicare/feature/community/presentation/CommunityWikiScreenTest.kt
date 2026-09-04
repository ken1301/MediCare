package com.example.medicare.feature.community.presentation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunityWikiScreenTest {
    @Test
    fun staleCommentRequestForDifferentArticleIsRejected() {
        assertFalse(isCurrentWikiCommentRequest(3L, 4L, 10L, 10L))
        assertFalse(isCurrentWikiCommentRequest(4L, 4L, 10L, 11L))
    }

    @Test
    fun currentCommentRequestForSelectedArticleIsAccepted() {
        assertTrue(isCurrentWikiCommentRequest(4L, 4L, 10L, 10L))
    }
}