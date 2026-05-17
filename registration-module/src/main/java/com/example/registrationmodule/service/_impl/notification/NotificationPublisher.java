package com.example.registrationmodule.service._impl.notification;

import com.example.registrationmodule.model.enumeration.NotificationType;
import com.example.registrationmodule.model.event.NotificationEvent;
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

    public void sendFriendRequestNotification(UUID senderId, UUID receiverId, UUID requestId, String senderUsername) {
        NotificationEvent event = NotificationEvent.builder()
                .initiatorId(senderId)
                .recipientId(receiverId)
                .entityId(requestId)
                .type(NotificationType.FRIEND_REQUEST_RECEIVED)
                .message(senderUsername + " sent you a friend request")
                .build();

        log.info("Sent friend request notification from {} to recipient: {}", senderId, receiverId);
        log.info("Event: {}", event);
        notificationSendingService.sendNotification(event);
    }

    public void sendFriendRequestAcceptedNotification(UUID senderId, UUID receiverId, UUID friendshipId, String receiverUsername) {
        NotificationEvent event = NotificationEvent.builder()
                .initiatorId(receiverId)
                .recipientId(senderId)
                .entityId(friendshipId)
                .type(NotificationType.FRIEND_REQUEST_ACCEPTED)
                .message(receiverUsername + " accepted your friend request")
                .build();


        log.info("Sent friend request accepted notification from {} to recipient: {}", receiverId, senderId);
        log.info("Event: {}", event);
        notificationSendingService.sendNotification(event);
    }

    public void sendNewFollowerNotification(UUID followerId, UUID followedId, UUID followId, String followerUsername) {
        NotificationEvent event = NotificationEvent.builder()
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

    public void sendFriendRequestCancelled(UUID friendRequestId) {
        NotificationEvent event = NotificationEvent.builder()
                .entityId(friendRequestId)
                .type(NotificationType.FRIEND_REQUEST_WITHDRAWN)
                .build();

        log.info("Friend request cancelled {}", friendRequestId);
        log.info("Event: {}", event);
        notificationSendingService.sendNotification(event);
    }

    public void sendPetPostLikedNotification(UUID postOwnerId, UUID likerId, UUID postId, String initiatorUsername) {

        NotificationEvent event = NotificationEvent.builder()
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
        NotificationEvent event = NotificationEvent.builder()
                .entityId(postId)
                .type(NotificationType.PET_POST_DELETED)
                .build();
        log.info("Sending an event, post with id: " + postId + " is deleted");
        notificationSendingService.sendNotification(event);
    }
}
