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

    public void sendPartnerRequestNotification(UUID recipientOwnerId, UUID initiatorOwnerId, UUID fromPetId, String fromPetName) {
        NotificationEventDTO event = NotificationEventDTO.builder()
                .initiatorId(initiatorOwnerId)
                .recipientId(recipientOwnerId)
                .entityId(fromPetId)
                .type(NotificationType.PET_PARTNER_REQUEST)
                .message(fromPetName + " wants to be partners with your pet")
                .build();
        notificationSendingService.sendNotification(event);
    }

    public void sendPartnerMatchNotification(UUID recipientOwnerId, UUID initiatorOwnerId, UUID partnerPetId, String partnerPetName) {
        NotificationEventDTO event = NotificationEventDTO.builder()
                .initiatorId(initiatorOwnerId)
                .recipientId(recipientOwnerId)
                .entityId(partnerPetId)
                .type(NotificationType.PET_PARTNER_MATCH)
                .message(partnerPetName + " is now partners with your pet")
                .build();
        notificationSendingService.sendNotification(event);
    }

    public void sendPartnerEndedNotification(UUID recipientOwnerId, UUID initiatorOwnerId, UUID initiatorPetId, String initiatorPetName) {
        NotificationEventDTO event = NotificationEventDTO.builder()
                .initiatorId(initiatorOwnerId)
                .recipientId(recipientOwnerId)
                .entityId(initiatorPetId)
                .type(NotificationType.PET_PARTNER_ENDED)
                .message(initiatorPetName + "'s partnership has ended")
                .build();
        notificationSendingService.sendNotification(event);
    }
}
