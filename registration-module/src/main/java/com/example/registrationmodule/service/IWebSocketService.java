package com.example.registrationmodule.service;

import com.example.registrationmodule.model.dto.notification.NotificationDTO;

import java.util.UUID;

public interface IWebSocketService {
    void sendNotificationToUser(UUID userId, NotificationDTO notificationDTO);
    void sendNotificationCountUpdate(UUID userId, long unreadCount);
}
