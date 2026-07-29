package com.example.fauna.notification.service.impl;

import com.example.fauna.notification.model.dto.NotificationEventDTO;
import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.model.enums.NotificationType;
import com.example.fauna.notification.repository.NotificationRepository;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationSendingServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private UserRepository userRepository;

    private NotificationSendingService notificationSendingService;

    private NotificationEventDTO notificationEventDTO;
    private UUID recipientId;
    private UUID initiatorId;

    @BeforeEach
    void setUp() {
        notificationSendingService = new NotificationSendingService(
                notificationRepository,
                userRepository
        );

        recipientId = UUID.randomUUID();
        initiatorId = UUID.randomUUID();

        Map<String, Object> payload = new HashMap<>();
        payload.put("activityId", UUID.randomUUID());
        notificationEventDTO = NotificationEventDTO.builder()
                .recipientId(recipientId)
                .initiatorId(initiatorId)
                .type(NotificationType.NEW_FOLLOWER)
                .message("sara started following you")
                .payload(payload)
                .build();
    }

    @Test
    @DisplayName("Should skip for self-notifications even when UUID instances differ")
    void shouldSkipForSelfNotification() {
        UUID userId = UUID.randomUUID();
        NotificationEventDTO selfEvent = NotificationEventDTO.builder()
                .initiatorId(userId)
                .recipientId(UUID.fromString(userId.toString()))
                .type(NotificationType.NEW_FOLLOWER)
                .build();

        notificationSendingService.sendNotificationBestEffort(selfEvent);

        verifyNoInteractions(notificationRepository);
    }

    @Test
    @DisplayName("Should skip save if recipient or initiator does not exist")
    void shouldSkipIfUsersNotExist() {
        when(userRepository.existsById(any(UUID.class))).thenReturn(false);

        NotificationEventDTO event = NotificationEventDTO.builder()
                .recipientId(UUID.randomUUID())
                .initiatorId(UUID.randomUUID())
                .type(NotificationType.NEW_FOLLOWER)
                .message("A message")
                .payload(Map.of())
                .build();

        notificationSendingService.sendNotificationBestEffort(event);

        verifyNoInteractions(notificationRepository);
    }

    @Test
    @DisplayName("Best-effort swallows exceptions from repository")
    void shouldSwallowExceptionOnPersistenceFailure() {
        when(userRepository.existsById(any(UUID.class))).thenReturn(true);
        when(notificationRepository.save(any(Notification.class))).thenThrow(new RuntimeException("boom"));

        assertDoesNotThrow(() -> notificationSendingService.sendNotificationBestEffort(notificationEventDTO));

        verify(notificationRepository).save(any(Notification.class));
    }

    @Test
    @DisplayName("Strict rethrows exceptions from repository")
    void strictRethrowsOnPersistenceFailure() {
        when(userRepository.existsById(any(UUID.class))).thenReturn(true);
        when(notificationRepository.save(any(Notification.class))).thenThrow(new RuntimeException("boom"));

        assertThrows(RuntimeException.class,
                () -> notificationSendingService.sendNotificationStrict(notificationEventDTO));
    }

    @Test
    @DisplayName("Should persist notification with payload copy")
    void shouldProcessNotificationSuccessfully() {
        when(userRepository.existsById(recipientId)).thenReturn(true);
        when(userRepository.existsById(initiatorId)).thenReturn(true);
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));

        notificationSendingService.sendNotificationStrict(notificationEventDTO);

        ArgumentCaptor<Notification> notificationCaptor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(notificationCaptor.capture());

        Notification captured = notificationCaptor.getValue();
        assertEquals(recipientId, captured.getRecipientId());
        assertEquals(initiatorId, captured.getInitiatorId());
        assertEquals(NotificationType.NEW_FOLLOWER, captured.getType());
        assertEquals("sara started following you", captured.getMessage());
        assertEquals(notificationEventDTO.getPayload().get("activityId"),
                captured.getPayload().get("activityId"));
        assertTrue(captured.getPayload() != notificationEventDTO.getPayload());
        int sizeBefore = captured.getPayload().size();
        notificationEventDTO.getPayload().put("mutatedAfter", true);
        assertEquals(sizeBefore, captured.getPayload().size());
        assertFalse(captured.getPayload().containsKey("mutatedAfter"));
    }

    @Test
    @DisplayName("Null payload persists as empty map")
    void nullPayloadBecomesEmpty() {
        when(userRepository.existsById(recipientId)).thenReturn(true);
        when(userRepository.existsById(initiatorId)).thenReturn(true);
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));

        NotificationEventDTO event = NotificationEventDTO.builder()
                .recipientId(recipientId)
                .initiatorId(initiatorId)
                .type(NotificationType.NEW_FOLLOWER)
                .message("msg")
                .payload(null)
                .build();

        notificationSendingService.sendNotificationStrict(event);

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(captor.capture());
        assertEquals(Map.of(), captor.getValue().getPayload());
    }
}
