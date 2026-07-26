package com.example.fauna.notification.service.impl;

import com.example.fauna.activity.model.enums.ActivityReactionType;
import com.example.fauna.notification.model.NotificationPayloadKeys;
import com.example.fauna.notification.model.dto.NotificationEventDTO;
import com.example.fauna.notification.model.enums.NotificationType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class NotificationPublisher {
    private final NotificationSendingService notificationSendingService;

    @Autowired
    public NotificationPublisher(NotificationSendingService notificationSendingService) {
        this.notificationSendingService = notificationSendingService;
    }

    public void sendNewFollowerNotification(UUID followerId, UUID followedId, String followerUsername) {
        notificationSendingService.sendNotificationBestEffort(NotificationEventDTO.builder()
                .initiatorId(followerId)
                .recipientId(followedId)
                .type(NotificationType.NEW_FOLLOWER)
                .message(followerUsername + " started following you")
                .payload(new HashMap<>())
                .build());
    }

    public void sendPartnerRequestNotification(
            UUID recipientOwnerId,
            UUID initiatorOwnerId,
            UUID requestId,
            UUID petId,
            String fromPetName,
            String toPetName) {
        Map<String, Object> payload = new HashMap<>();
        payload.put(NotificationPayloadKeys.REQUEST_ID, requestId);
        payload.put(NotificationPayloadKeys.PET_ID, petId);
        notificationSendingService.sendNotificationStrict(NotificationEventDTO.builder()
                .initiatorId(initiatorOwnerId)
                .recipientId(recipientOwnerId)
                .type(NotificationType.PET_PARTNER_REQUEST)
                .message(fromPetName + " wants to be partners with " + toPetName)
                .payload(payload)
                .build());
    }

    public void sendPartnerMatchNotification(
            UUID recipientOwnerId,
            UUID initiatorOwnerId,
            UUID matchId,
            UUID petId,
            String partnerPetName,
            String yourPetName) {
        Map<String, Object> payload = new HashMap<>();
        payload.put(NotificationPayloadKeys.MATCH_ID, matchId);
        payload.put(NotificationPayloadKeys.PET_ID, petId);
        notificationSendingService.sendNotificationStrict(NotificationEventDTO.builder()
                .initiatorId(initiatorOwnerId)
                .recipientId(recipientOwnerId)
                .type(NotificationType.PET_PARTNER_MATCH)
                .message(partnerPetName + " is now partners with " + yourPetName)
                .payload(payload)
                .build());
    }

    public void sendPartnerEndedNotification(
            UUID recipientOwnerId,
            UUID initiatorOwnerId,
            UUID matchId,
            UUID petId,
            String petAName,
            String petBName) {
        Map<String, Object> payload = new HashMap<>();
        payload.put(NotificationPayloadKeys.MATCH_ID, matchId);
        payload.put(NotificationPayloadKeys.PET_ID, petId);
        notificationSendingService.sendNotificationStrict(NotificationEventDTO.builder()
                .initiatorId(initiatorOwnerId)
                .recipientId(recipientOwnerId)
                .type(NotificationType.PET_PARTNER_ENDED)
                .message(petAName + " and " + petBName + " are no longer partners")
                .payload(payload)
                .build());
    }

    public void sendActivityReactionNotification(
            UUID authorId,
            UUID reactorId,
            UUID activityId,
            String reactorUsername,
            ActivityReactionType reactionType) {
        Map<String, Object> payload = new HashMap<>();
        payload.put(NotificationPayloadKeys.ACTIVITY_ID, activityId);
        payload.put(NotificationPayloadKeys.REACTION_TYPE, reactionType.name());
        notificationSendingService.sendNotificationBestEffort(NotificationEventDTO.builder()
                .initiatorId(reactorId)
                .recipientId(authorId)
                .type(NotificationType.ACTIVITY_REACTION)
                .message(reactorUsername + " reacted to your activity")
                .payload(payload)
                .build());
    }
}
