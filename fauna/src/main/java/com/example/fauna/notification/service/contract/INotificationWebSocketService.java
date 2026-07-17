package com.example.fauna.notification.service;

import com.example.fauna.notification.model.dto.NotificationDTO;

import java.util.UUID;

public interface INotificationWebSocketService {
    void sendNotificationToUser(UUID userId, NotificationDTO notificationDTO);
    void sendNotificationCountUpdate(UUID userId, long unreadCount);
}
