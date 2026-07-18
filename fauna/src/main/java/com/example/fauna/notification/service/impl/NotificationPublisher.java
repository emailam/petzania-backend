package com.example.fauna.notification.service.impl;

import com.example.fauna.notification.model.dto.NotificationEventDTO;
import com.example.fauna.notification.model.enums.NotificationType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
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
        notificationSendingService.sendNotification(event);
    }

    public void sendPartnerMatchNotification(UUID recipientOwnerId, UUID initiatorOwnerId, UUID matchId, String petName) {
        NotificationEventDTO event = NotificationEventDTO.builder()
                .initiatorId(initiatorOwnerId)
                .recipientId(recipientOwnerId)
                .entityId(matchId)
                .type(NotificationType.PET_PARTNER_MATCH)
                .message(petName + " is a new match for your pet")
                .build();
        notificationSendingService.sendNotification(event);
    }
}
