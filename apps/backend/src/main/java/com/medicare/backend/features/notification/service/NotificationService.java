package com.medicare.backend.features.notification.service;

import com.medicare.backend.features.auth.entity.User;
import com.medicare.backend.features.notification.enums.NotificationType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface NotificationService {

    void createNotificationForUser(User user, String title, String message, NotificationType type, String referenceType, Long referenceId);

    void createNotificationForUsers(List<User> users, String title, String message, NotificationType type, String referenceType, Long referenceId);

    int createMedicationReminderIfAbsent(List<User> users, String title, String message, Long referenceId);

    Page<com.medicare.backend.features.notification.dto.response.NotificationResponse> getUserNotifications(Long userId, NotificationType type, Pageable pageable);

    com.medicare.backend.features.notification.dto.response.NotificationResponse markAsRead(Long notificationId, Long userId);

    com.medicare.backend.features.notification.dto.response.UnreadCountResponse markAllAsRead(Long userId);

    com.medicare.backend.features.notification.dto.response.UnreadCountResponse getUnreadCount(Long userId);
}
