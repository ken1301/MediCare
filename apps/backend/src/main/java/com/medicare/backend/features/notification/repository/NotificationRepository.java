package com.medicare.backend.features.notification.repository;

import com.medicare.backend.features.notification.entity.Notification;
import com.medicare.backend.features.notification.enums.NotificationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    boolean existsByUser_IdAndReferenceTypeAndReferenceId(
            Long userId, String referenceType, Long referenceId);

    @Query("SELECT COUNT(n) FROM Notification n WHERE n.user.id = :userId AND n.isRead = false")
    long countUnreadNotifications(@Param("userId") Long userId);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "user")
    Page<Notification> findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "user")
    Page<Notification> findByUserIdAndTypeOrderByCreatedAtDescIdDesc(Long userId, NotificationType type, Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Notification n SET n.isRead = true WHERE n.user.id = :userId AND n.isRead = false")
    int markAllAsReadByUserId(@Param("userId") Long userId);

    @Modifying
    @Query(value = """
            INSERT INTO notifications
                (created_at, updated_at, is_read, message, reference_id,
                 reference_type, title, type, user_id)
            VALUES
                (CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, false, :message, :referenceId,
                 :referenceType, :title, 'MEDICATION', :userId)
            ON CONFLICT (user_id, reference_type, reference_id)
                WHERE type = 'MEDICATION'
                  AND reference_type = 'MEDICATION_LOG'
                  AND reference_id IS NOT NULL
            DO NOTHING
            """, nativeQuery = true)
    int insertMedicationReminderIfAbsent(
            @Param("userId") Long userId,
            @Param("title") String title,
            @Param("message") String message,
            @Param("referenceType") String referenceType,
            @Param("referenceId") Long referenceId);
}
