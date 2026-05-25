package com.example.fauna.service;

import com.example.fauna.model.dto.notification.NotificationDTO;

import java.util.UUID;

public interface IWebSocketService {
    void sendNotificationToUser(UUID userId, NotificationDTO notificationDTO);
    void sendNotificationCountUpdate(UUID userId, long unreadCount);
}
