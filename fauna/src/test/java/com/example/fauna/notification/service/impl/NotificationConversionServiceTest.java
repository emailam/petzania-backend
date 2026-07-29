package com.example.fauna.notification.service.impl;

import com.example.fauna.notification.model.NotificationPayloadKeys;
import com.example.fauna.notification.model.dto.NotificationDTO;
import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.model.enums.NotificationStatus;
import com.example.fauna.notification.model.enums.NotificationType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotificationConversionServiceTest {

    private final NotificationConversionService conversionService = new NotificationConversionService();

    @Test
    void mapsFieldsAndCopiesPayloadWithoutEntityId() {
        UUID id = UUID.randomUUID();
        UUID initiator = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        Map<String, Object> payload = new HashMap<>();
        payload.put(NotificationPayloadKeys.MATCH_ID, UUID.randomUUID());
        payload.put(NotificationPayloadKeys.PET_ID, UUID.randomUUID());

        Notification notification = Notification.builder()
                .notificationId(id)
                .initiatorId(initiator)
                .recipientId(recipient)
                .type(NotificationType.PET_PARTNER_MATCH)
                .message("Max is now partners with Luna")
                .status(NotificationStatus.UNREAD)
                .createdAt(Instant.parse("2024-01-01T00:00:00Z"))
                .payload(payload)
                .build();

        NotificationDTO dto = conversionService.toNotificationDTO(notification);

        assertEquals(id, dto.getNotificationId());
        assertEquals(initiator, dto.getInitiatorId());
        assertEquals(recipient, dto.getRecipientId());
        assertEquals(NotificationType.PET_PARTNER_MATCH, dto.getType());
        assertEquals("Max is now partners with Luna", dto.getMessage());
        assertEquals(payload.get(NotificationPayloadKeys.MATCH_ID),
                dto.getPayload().get(NotificationPayloadKeys.MATCH_ID));
        assertNotSame(payload, dto.getPayload());
        payload.put("extra", true);
        assertTrue(!dto.getPayload().containsKey("extra"));
    }

    @Test
    void nullPayloadBecomesEmptyMap() {
        Notification notification = Notification.builder()
                .notificationId(UUID.randomUUID())
                .initiatorId(UUID.randomUUID())
                .recipientId(UUID.randomUUID())
                .type(NotificationType.NEW_FOLLOWER)
                .message("x")
                .status(NotificationStatus.READ)
                .createdAt(Instant.now())
                .payload(null)
                .build();

        NotificationDTO dto = conversionService.toNotificationDTO(notification);
        assertTrue(dto.getPayload().isEmpty());
    }
}
