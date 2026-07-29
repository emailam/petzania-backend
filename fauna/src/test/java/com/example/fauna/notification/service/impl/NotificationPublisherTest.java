package com.example.fauna.notification.service.impl;

import com.example.fauna.activity.model.enums.ActivityReactionType;
import com.example.fauna.notification.model.NotificationPayloadKeys;
import com.example.fauna.notification.model.dto.NotificationEventDTO;
import com.example.fauna.notification.model.enums.NotificationType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class NotificationPublisherTest {

    @Mock
    private NotificationSendingService notificationSendingService;

    private NotificationPublisher publisher;

    private UUID initiator;
    private UUID recipient;

    @BeforeEach
    void setUp() {
        publisher = new NotificationPublisher(notificationSendingService);
        initiator = UUID.randomUUID();
        recipient = UUID.randomUUID();
    }

    @Test
    @DisplayName("Follow notification has correct message and empty stored payload")
    void follow() {
        publisher.sendNewFollowerNotification(initiator, recipient, "sara");

        NotificationEventDTO event = captureBestEffort();
        assertEquals(NotificationType.NEW_FOLLOWER, event.getType());
        assertEquals(initiator, event.getInitiatorId());
        assertEquals(recipient, event.getRecipientId());
        assertEquals("sara started following you", event.getMessage());
        assertTrue(event.getPayload().isEmpty());
    }

    @Test
    @DisplayName("Request notification stores requestId and petId with both pet names")
    void request() {
        UUID requestId = UUID.randomUUID();
        UUID petId = UUID.randomUUID();

        publisher.sendPartnerRequestNotification(recipient, initiator, requestId, petId, "Luna", "Max");

        NotificationEventDTO event = captureStrict();
        assertEquals(NotificationType.PET_PARTNER_REQUEST, event.getType());
        assertEquals("Luna wants to be partners with Max", event.getMessage());
        assertEquals(requestId, event.getPayload().get(NotificationPayloadKeys.REQUEST_ID));
        assertEquals(petId, event.getPayload().get(NotificationPayloadKeys.PET_ID));
    }

    @Test
    @DisplayName("Match notification stores matchId and petId with both pet names")
    void match() {
        UUID matchId = UUID.randomUUID();
        UUID petId = UUID.randomUUID();

        publisher.sendPartnerMatchNotification(recipient, initiator, matchId, petId, "Max", "Luna");

        NotificationEventDTO event = captureStrict();
        assertEquals(NotificationType.PET_PARTNER_MATCH, event.getType());
        assertEquals("Max is now partners with Luna", event.getMessage());
        assertEquals(matchId, event.getPayload().get(NotificationPayloadKeys.MATCH_ID));
        assertEquals(petId, event.getPayload().get(NotificationPayloadKeys.PET_ID));
    }

    @Test
    @DisplayName("Ended notification stores matchId and petId with both names")
    void ended() {
        UUID matchId = UUID.randomUUID();
        UUID petId = UUID.randomUUID();

        publisher.sendPartnerEndedNotification(recipient, initiator, matchId, petId, "Luna", "Max");

        NotificationEventDTO event = captureStrict();
        assertEquals(NotificationType.PET_PARTNER_ENDED, event.getType());
        assertEquals("Luna and Max are no longer partners", event.getMessage());
        assertEquals(matchId, event.getPayload().get(NotificationPayloadKeys.MATCH_ID));
        assertEquals(petId, event.getPayload().get(NotificationPayloadKeys.PET_ID));
    }

    @Test
    @DisplayName("Reaction notification stores activityId and reactionType")
    void reaction() {
        UUID activityId = UUID.randomUUID();

        publisher.sendActivityReactionNotification(
                recipient, initiator, activityId, "mike", ActivityReactionType.LOVE);

        NotificationEventDTO event = captureBestEffort();
        assertEquals(NotificationType.ACTIVITY_REACTION, event.getType());
        assertEquals("mike reacted to your activity", event.getMessage());
        assertEquals(activityId, event.getPayload().get(NotificationPayloadKeys.ACTIVITY_ID));
        assertEquals("LOVE", event.getPayload().get(NotificationPayloadKeys.REACTION_TYPE));
    }

    private NotificationEventDTO captureBestEffort() {
        ArgumentCaptor<NotificationEventDTO> captor = ArgumentCaptor.forClass(NotificationEventDTO.class);
        verify(notificationSendingService).sendNotificationBestEffort(captor.capture());
        return captor.getValue();
    }

    private NotificationEventDTO captureStrict() {
        ArgumentCaptor<NotificationEventDTO> captor = ArgumentCaptor.forClass(NotificationEventDTO.class);
        verify(notificationSendingService).sendNotificationStrict(captor.capture());
        return captor.getValue();
    }
}
