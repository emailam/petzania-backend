package com.example.fauna.notification.service;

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
        log.info("Sending real-time notification to user: {}", userId);

        try {
            // Send to specific user's notification channel
            String destination = "/user/" + userId + "/queue/notifications";
            messagingTemplate.convertAndSend(destination, notificationDTO);

            log.info("Notification sent successfully to destination: {}", destination);
        } catch(Exception e){
            log.error("Failed to send notification to user: {}", userId, e);
        }
    }

    @Override
    public void sendNotificationCountUpdate(UUID userId, long unreadCount) {
        log.info("Sending notification count update to user: {} - count: {}", userId, unreadCount);

        try {
            String destination = "/user/" + userId + "/queue/notification-count";
            messagingTemplate.convertAndSend(destination, unreadCount);

            log.info("Notification count sent successfully to destination: {}", destination);
        } catch(Exception e){
            log.error("Failed to send notification count to user: {}", userId, e);
        }
    }
}
