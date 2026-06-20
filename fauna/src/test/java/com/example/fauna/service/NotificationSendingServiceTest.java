package com.example.fauna.service;

import com.example.fauna.model.dto.notification.NotificationDTO;
import com.example.fauna.model.entity.notification.Notification;
import com.example.fauna.model.enumeration.NotificationStatus;
import com.example.fauna.model.enumeration.NotificationType;
import com.example.fauna.model.event.NotificationEvent;
import com.example.fauna.repository.notification.NotificationRepository;
import com.example.fauna.repository.user_management.UserRepository;
import com.example.fauna.service._impl.notification.NotificationSendingService;
import com.example.fauna.service._impl.notification.NotificationUnreadCounterService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationSendingServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private IWebSocketService webSocketService;

    @Mock
    private IDTOConversionService dtoConversionService;

    @Mock
    private UserRepository userRepository;

    private TrackingUnreadCounter unreadCounter;
    private NotificationSendingService notificationSendingService;

    private NotificationEvent notificationEvent;
    private Notification savedNotification;
    private NotificationDTO notificationDTO;
    private UUID recipientId;

    @BeforeEach
    void setUp() {
        unreadCounter = new TrackingUnreadCounter();
        notificationSendingService = new NotificationSendingService(
                notificationRepository,
                webSocketService,
                dtoConversionService,
                userRepository,
                unreadCounter
        );

        recipientId = UUID.randomUUID();

        notificationEvent = NotificationEvent.builder()
                .recipientId(recipientId)
                .initiatorId(UUID.randomUUID())
                .type(NotificationType.NEW_FOLLOWER)
                .message("John Doe accepted your friend request")
                .build();

        savedNotification = Notification.builder()
                .notificationId(UUID.randomUUID())
                .recipientId(recipientId)
                .initiatorId(UUID.randomUUID())
                .type(NotificationType.NEW_FOLLOWER)
                .message("John Doe accepted your friend request")
                .status(NotificationStatus.UNREAD)
                .createdAt(Instant.now())
                .build();

        notificationDTO = NotificationDTO.builder()
                .notificationId(savedNotification.getNotificationId())
                .recipientId(recipientId)
                .initiatorId(UUID.randomUUID())
                .type(NotificationType.NEW_FOLLOWER)
                .message("John Doe accepted your friend request")
                .status(NotificationStatus.UNREAD)
                .createdAt(savedNotification.getCreatedAt())
                .build();
    }

    @Test
    @DisplayName("Should delete by entityId on PET_POST_DELETED event")
    void shouldDeleteByEntityIdOnPetPostDeleted() {
        NotificationEvent deletedEvent = NotificationEvent.builder()
                .entityId(UUID.randomUUID())
                .type(NotificationType.PET_POST_DELETED)
                .build();

        notificationSendingService.sendNotification(deletedEvent);

        verify(notificationRepository).deleteByEntityId(deletedEvent.getEntityId());
        verifyNoMoreInteractions(notificationRepository, webSocketService, dtoConversionService);
    }

    @Test
    @DisplayName("Should skip for self-notifications (initiator == recipient)")
    void shouldSkipForSelfNotification() {
        UUID userId = UUID.randomUUID();
        NotificationEvent selfEvent = NotificationEvent.builder()
                .initiatorId(userId)
                .recipientId(userId)
                .type(NotificationType.NEW_FOLLOWER)
                .build();

        notificationSendingService.sendNotification(selfEvent);

        verifyNoMoreInteractions(notificationRepository, webSocketService, dtoConversionService);
    }

    @Test
    @DisplayName("Should skip save if recipient or initiator does not exist")
    void shouldSkipIfUsersNotExist() {
        when(userRepository.existsById(any(UUID.class))).thenReturn(false);

        NotificationEvent event = NotificationEvent.builder()
                .recipientId(UUID.randomUUID())
                .initiatorId(UUID.randomUUID())
                .type(NotificationType.NEW_FOLLOWER)
                .message("A message")
                .entityId(UUID.randomUUID())
                .build();

        notificationSendingService.sendNotification(event);

        verifyNoInteractions(notificationRepository, webSocketService, dtoConversionService);
    }

    @Test
    @DisplayName("Should swallow exceptions from repository like former listener discard behavior")
    void shouldSwallowExceptionOnPersistenceFailure() {
        when(userRepository.existsById(any(UUID.class))).thenReturn(true);
        when(notificationRepository.save(any(Notification.class))).thenThrow(new RuntimeException("first error"));

        NotificationEvent event = NotificationEvent.builder()
                .recipientId(UUID.randomUUID())
                .initiatorId(UUID.randomUUID())
                .entityId(UUID.randomUUID())
                .type(NotificationType.PET_POST_LIKED)
                .build();

        assertDoesNotThrow(() -> notificationSendingService.sendNotification(event));

        verify(notificationRepository).save(any(Notification.class));
        verify(webSocketService, never()).sendNotificationToUser(any(), any());
    }

    @Test
    @DisplayName("Should process notification successfully")
    void shouldProcessNotificationSuccessfully() {
        when(userRepository.existsById(notificationEvent.getRecipientId())).thenReturn(true);
        when(userRepository.existsById(notificationEvent.getInitiatorId())).thenReturn(true);
        when(notificationRepository.save(any(Notification.class))).thenReturn(savedNotification);
        when(dtoConversionService.toDTO(savedNotification)).thenReturn(notificationDTO);

        notificationSendingService.sendNotification(notificationEvent);

        ArgumentCaptor<Notification> notificationCaptor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(notificationCaptor.capture());

        Notification capturedNotification = notificationCaptor.getValue();
        assertEquals(recipientId, capturedNotification.getRecipientId());
        assertEquals(NotificationType.NEW_FOLLOWER, capturedNotification.getType());
        assertEquals("John Doe accepted your friend request", capturedNotification.getMessage());

        verify(webSocketService).sendNotificationToUser(recipientId, notificationDTO);
        verify(dtoConversionService).toDTO(savedNotification);
        assertEquals(recipientId, unreadCounter.lastIncrementedUserId());
    }

    @Test
    @DisplayName("Should swallow repository exceptions")
    void shouldSwallowRepositoryException() {
        when(userRepository.existsById(notificationEvent.getRecipientId())).thenReturn(true);
        when(userRepository.existsById(notificationEvent.getInitiatorId())).thenReturn(true);
        when(notificationRepository.save(any(Notification.class))).thenThrow(new RuntimeException("Database error"));

        assertDoesNotThrow(() -> notificationSendingService.sendNotification(notificationEvent));

        verify(notificationRepository).save(any(Notification.class));
        verify(webSocketService, never()).sendNotificationToUser(any(), any());
    }

    @Test
    @DisplayName("Should catch WebSocket errors after persist")
    void shouldCatchWebSocketException() {
        when(notificationRepository.save(any(Notification.class))).thenReturn(savedNotification);
        when(dtoConversionService.toDTO(savedNotification)).thenReturn(notificationDTO);
        when(userRepository.existsById(notificationEvent.getRecipientId())).thenReturn(true);
        when(userRepository.existsById(notificationEvent.getInitiatorId())).thenReturn(true);
        doThrow(new RuntimeException("WebSocket error"))
                .when(webSocketService).sendNotificationToUser(any(), any());

        assertDoesNotThrow(() -> notificationSendingService.sendNotification(notificationEvent));

        verify(notificationRepository).save(any(Notification.class));
        verify(webSocketService).sendNotificationToUser(recipientId, notificationDTO);
    }

    @Test
    @DisplayName("Should catch conversion service errors after save")
    void shouldCatchConversionServiceException() {
        when(userRepository.existsById(notificationEvent.getRecipientId())).thenReturn(true);
        when(userRepository.existsById(notificationEvent.getInitiatorId())).thenReturn(true);
        when(notificationRepository.save(any(Notification.class))).thenReturn(savedNotification);
        when(dtoConversionService.toDTO(savedNotification)).thenThrow(new RuntimeException("Conversion error"));

        assertDoesNotThrow(() -> notificationSendingService.sendNotification(notificationEvent));

        verify(notificationRepository).save(any(Notification.class));
        verify(dtoConversionService).toDTO(savedNotification);
        verify(webSocketService, never()).sendNotificationToUser(any(), any());
    }

    private static final class TrackingUnreadCounter extends NotificationUnreadCounterService {
        private UUID lastIncremented;

        TrackingUnreadCounter() {
            super(null, null);
        }

        @Override
        public void increment(UUID userId) {
            lastIncremented = userId;
        }

        UUID lastIncrementedUserId() {
            return lastIncremented;
        }
    }
}
