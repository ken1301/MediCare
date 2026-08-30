package com.example.medicare.feature.notifications.presentation

import com.example.medicare.feature.auth.domain.model.AppRole
import com.example.medicare.feature.notifications.domain.model.NotificationItem
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationRoutingTest {
    @Test
    fun groupChatNotification_opensGroupChatForUser() {
        val result = resolveNotificationRouting(notification("GROUP_CHAT", 22L), AppRole.USER)

        assertEquals(NotificationDestination.GROUP_CHAT, result.destination)
    }

    @Test
    fun groupPostNotification_opensGroupPostsForDoctor() {
        val result = resolveNotificationRouting(notification("GROUP_POST", 33L), AppRole.DOCTOR)

        assertEquals(NotificationDestination.GROUP_POST, result.destination)
    }

    @Test
    fun groupNotificationWithoutValidReference_isNotOpened() {
        assertEquals(
            NotificationDestination.NONE,
            resolveNotificationRouting(notification("GROUP_CHAT", 0L), AppRole.USER).destination
        )
    }

    private fun notification(referenceType: String, referenceId: Long): NotificationItem {
        return NotificationItem(
            id = 1L,
            userId = 7L,
            title = "Thông báo",
            message = "Nội dung",
            type = "CHAT",
            referenceType = referenceType,
            referenceId = referenceId,
            isRead = false,
            createdAt = null
        )
    }
}
