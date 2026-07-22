package com.example.fauna.notification.repository;


import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.model.enums.NotificationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    Page<Notification> findByRecipientId(UUID recipientId, Pageable pageable);

    int countByRecipientIdAndStatus(UUID recipientId, NotificationStatus status);

    boolean existsByRecipientIdAndStatus(UUID recipientId, NotificationStatus status);

    @Query("SELECT MAX(n.createdAt) FROM Notification n WHERE n.recipientId = :recipientId")
    Instant findMaxCreatedAt(@Param("recipientId") UUID recipientId);

    List<Notification> findByRecipientIdAndCreatedAtGreaterThanOrderByCreatedAtDesc(
            UUID recipientId, Instant since, Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Notification n SET n.status = 'READ' WHERE n.notificationId = :notificationId AND n.status = 'UNREAD'")
    int markAsRead(@Param("notificationId") UUID notificationId);

    @Modifying
    @Query("UPDATE Notification n SET n.status = 'READ' WHERE n.status = 'UNREAD' and n.recipientId = :ownerId")
    int markAllAsRead(@Param("ownerId") UUID ownerId);

    void deleteByNotificationId(UUID notificationId);

    void deleteByEntityId(UUID entityId);

    // Used by the user-deletion cascade (covers notifications received and triggered by the user).
    @Modifying
    @Query("UPDATE Notification n SET n.deletedAt = :now WHERE (n.recipientId = :userId OR n.initiatorId = :userId) AND n.deletedAt IS NULL")
    void softDeleteByUser(@Param("userId") UUID userId, @Param("now") Instant now);
}