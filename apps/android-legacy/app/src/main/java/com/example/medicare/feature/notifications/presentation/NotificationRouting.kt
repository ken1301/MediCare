package com.example.medicare.feature.notifications.presentation

import com.example.medicare.feature.auth.domain.model.AppRole
import com.example.medicare.feature.notifications.domain.model.NotificationItem

internal enum class NotificationDestination {
    NONE,
    DOCTOR_VERIFICATION,
    DOCTOR_WORKSPACE,
    PATIENT_BOOKINGS,
    GROUP_CHAT,
    GROUP_POST,
    FAMILY_TAB,
    MEDICINE_SCHEDULE,
    HOME_TAB,
    PROFILE_TAB
}

internal data class NotificationRoutingDecision(
    val destination: NotificationDestination,
    val shouldRefreshUser: Boolean = false,
    val consumeOnly: Boolean = false
)

internal fun resolveNotificationRouting(
    notification: NotificationItem,
    role: AppRole?
): NotificationRoutingDecision {
    val referenceType = notification.referenceType?.trim()?.uppercase()
    val notificationType = notification.type.trim().uppercase()

    return when (referenceType) {
        "BOOKING_REQUEST" -> NotificationRoutingDecision(
            destination = if (role == AppRole.DOCTOR) {
                NotificationDestination.DOCTOR_WORKSPACE
            } else {
                NotificationDestination.PATIENT_BOOKINGS
            }
        )

        "DOCTOR_VERIFICATION" -> NotificationRoutingDecision(
            destination = NotificationDestination.DOCTOR_VERIFICATION,
            shouldRefreshUser = true
        )

        "ADMIN_USER_ROLE",
        "ADMIN_USER_STATUS" -> NotificationRoutingDecision(
            destination = NotificationDestination.NONE,
            shouldRefreshUser = true,
            consumeOnly = true
        )

        "GROUP_CHAT" -> groupTargetDecision(NotificationDestination.GROUP_CHAT, notification)
        "GROUP_POST" -> groupTargetDecision(NotificationDestination.GROUP_POST, notification)
        "FAMILY",
        "FAMILY_INVITATION",
        "FAMILY_CHAT" -> NotificationRoutingDecision(NotificationDestination.FAMILY_TAB)

        "MEDICATION_LOG" -> NotificationRoutingDecision(NotificationDestination.MEDICINE_SCHEDULE)

        "APPOINTMENT" -> NotificationRoutingDecision(NotificationDestination.HOME_TAB)

        "GROWTH_RECORD" -> NotificationRoutingDecision(NotificationDestination.PROFILE_TAB)

        else -> when (notificationType) {
            "FAMILY" -> NotificationRoutingDecision(NotificationDestination.FAMILY_TAB)
            "MEDICATION" -> NotificationRoutingDecision(NotificationDestination.MEDICINE_SCHEDULE)
            "APPOINTMENT" -> NotificationRoutingDecision(
                destination = if (role == AppRole.DOCTOR) {
                    NotificationDestination.DOCTOR_WORKSPACE
                } else {
                    NotificationDestination.HOME_TAB
                }
            )

            "GROWTH" -> NotificationRoutingDecision(NotificationDestination.PROFILE_TAB)
            "CHAT" -> NotificationRoutingDecision(
                destination = if (role == AppRole.DOCTOR) {
                    NotificationDestination.DOCTOR_WORKSPACE
                } else {
                    NotificationDestination.FAMILY_TAB
                }
            )

            else -> NotificationRoutingDecision(
                destination = NotificationDestination.NONE,
                consumeOnly = true
            )
        }
    }
}

private fun groupTargetDecision(
    destination: NotificationDestination,
    notification: NotificationItem
): NotificationRoutingDecision {
    return if (notification.referenceId != null && notification.referenceId > 0L) {
        NotificationRoutingDecision(destination)
    } else {
        NotificationRoutingDecision(
            destination = NotificationDestination.NONE,
            consumeOnly = true
        )
    }
}
