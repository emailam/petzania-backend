package com.example.fauna.notification.service.impl;

import com.example.fauna.notification.model.dto.NotificationDTO;
import com.example.fauna.notification.service.contract.INotificationWebSocketService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationWebSocketService implements INotificationWebSocketService {
    private final SimpMessagingTemplate messagingTemplate;

    @Override
    public void sendNotificationToUser(UUID userId, NotificationDTO notificationDTO) {
        try {
            messagingTemplate.convertAndSend("/user/" + userId + "/queue/notifications", notificationDTO);
        } catch (Exception e) {
            log.error("ws notify failed userId={}", userId, e);
        }
    }

    @Override
    public void sendNotificationCountUpdate(UUID userId, long unreadCount) {
        try {
            messagingTemplate.convertAndSend("/user/" + userId + "/queue/notification-count", unreadCount);
        } catch (Exception e) {
            log.error("ws count failed userId={}", userId, e);
        }
    }
}
