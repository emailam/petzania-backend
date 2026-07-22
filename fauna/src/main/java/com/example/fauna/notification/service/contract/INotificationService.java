package com.example.fauna.notification.service.contract;

import com.example.fauna.notification.model.dto.NotificationDTO;
import com.example.fauna.notification.model.dto.NotificationSyncDTO;
import org.springframework.data.domain.Page;

import java.time.Instant;
import java.util.UUID;

public interface INotificationService {
    Page<NotificationDTO> getNotificationsByRecipient(UUID recipientId, int page, int size, String sortBy, String direction);

    int getUnreadNotificationCount(UUID recipientId);

    boolean hasUnreadNotifications(UUID recipientId);

    Instant latestNotificationTimestamp(UUID recipientId);

    NotificationSyncDTO getNotificationSync(UUID recipientId, Instant since, int limit, boolean hasNew, Instant now);

    boolean markAsRead(UUID ownerId, UUID notificationId);

    boolean markAllRead(UUID ownerId);

    boolean deleteNotification(UUID ownerId, UUID notificationId);
}
