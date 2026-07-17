package com.example.fauna.notification.service;

import com.example.fauna.notification.model.dto.NotificationEventDTO;
import com.example.fauna.notification.model.enums.NotificationType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.util.UUID;
@Service
@Slf4j
public class NotificationPublisher {
    private final NotificationSendingService notificationSendingService;
    @Autowired
    public NotificationPublisher(NotificationSendingService notificationSendingService) {
        this.notificationSendingService = notificationSendingService;
    }

    public void sendNewFollowerNotification(UUID followerId, UUID followedId, UUID followId, String followerUsername) {
        NotificationEventDTO event = NotificationEventDTO.builder()
                .initiatorId(followerId)
                .recipientId(followedId)
                .entityId(followId)
                .type(NotificationType.NEW_FOLLOWER)
                .message(followerUsername + " started following you")
                .build();

        log.info("Sent new follower notification from {} to recipient: {}", followerId, followedId);
        log.info("Event: {}", event);
        notificationSendingService.sendNotification(event);
    }

    public void sendPetPostLikedNotification(UUID postOwnerId, UUID likerId, UUID postId, String initiatorUsername) {

        NotificationEventDTO event = NotificationEventDTO.builder()
                .initiatorId(likerId)
                .recipientId(postOwnerId)
                .entityId(postId)
                .type(NotificationType.PET_POST_LIKED)
                .message(initiatorUsername + " liked your post")
                .build();
        log.info("Sending a notification: " + event);
        notificationSendingService.sendNotification(event);
    }

    public void sendPetPostDeleted(UUID postId) {
        NotificationEventDTO event = NotificationEventDTO.builder()
                .entityId(postId)
                .type(NotificationType.PET_POST_DELETED)
                .build();
        log.info("Sending an event, post with id: " + postId + " is deleted");
        notificationSendingService.sendNotification(event);
    }
}
