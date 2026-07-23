package com.example.fauna.notification.service.contract;

import com.example.fauna.notification.model.dto.NotificationDTO;
import org.springframework.data.domain.Page;

import java.time.Instant;
import java.util.UUID;

public interface INotificationService {
    Page<NotificationDTO> getNotificationsByRecipient(UUID recipientId, int page, int size, String sortBy, String direction);

    boolean hasUnreadNotifications(UUID recipientId);

    Instant latestNotificationTimestamp(UUID recipientId);

    boolean markAsRead(UUID ownerId, UUID notificationId);

    boolean markAllRead(UUID ownerId);

    boolean deleteNotification(UUID ownerId, UUID notificationId);
}
