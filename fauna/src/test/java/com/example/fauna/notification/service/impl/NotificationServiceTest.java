package com.example.fauna.notification.service.impl;


import com.example.fauna.notification.service.contract.INotificationConversionService;
import com.example.fauna.notification.service.contract.INotificationWebSocketService;
import com.example.fauna.notification.model.exception.NotificationNotFound;
import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.notification.model.dto.NotificationDTO;
import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.model.enums.NotificationStatus;
import com.example.fauna.notification.model.enums.NotificationType;
import com.example.fauna.notification.repository.NotificationRepository;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private INotificationConversionService notificationConversionService;

    @Mock
    private INotificationWebSocketService webSocketService;

    @Mock
    private NotificationUnreadCounterService unreadCounter;

    @InjectMocks
    private NotificationService notificationService;

    private UUID userId;
    private UUID notificationId;
    private Notification notification;
    private NotificationDTO notificationDTO;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        notificationId = UUID.randomUUID();

        notification = Notification.builder()
                .notificationId(notificationId)
                .recipientId(userId)
                .initiatorId(userId)
                .type(NotificationType.NEW_FOLLOWER)
                .message("Test notification")
                .status(NotificationStatus.UNREAD)
                .createdAt(Instant.now())
                .build();

        notificationDTO = NotificationDTO.builder()
                .notificationId(notificationId)
                .recipientId(userId)
                .type(NotificationType.NEW_FOLLOWER)
                .message("Test notification")
                .status(NotificationStatus.UNREAD)
                .createdAt(notification.getCreatedAt())
                .build();
    }

    @Nested
    @DisplayName("getNotificationsByRecipient Tests")
    class GetNotificationsByRecipientTests {

        @Test
        @DisplayName("Should return paginated notifications successfully")
        void shouldReturnPaginatedNotifications() {
            // Arrange
            when(userRepository.existsById(userId)).thenReturn(true);

            List<Notification> notifications = Arrays.asList(notification);
            Page<Notification> notificationPage = new PageImpl<>(notifications);

            when(notificationRepository.findByRecipientId(eq(userId), any(Pageable.class)))
                    .thenReturn(notificationPage);
            when(notificationConversionService.toNotificationDTO(notification)).thenReturn(notificationDTO);

            // Act
            Page<NotificationDTO> result = notificationService.getNotificationsByRecipient(
                    userId, 0, 10, "createdAt", "desc");

            // Assert
            assertNotNull(result);
            assertEquals(1, result.getTotalElements());
            assertEquals(notificationDTO, result.getContent().get(0));

            verify(userRepository).existsById(userId);
            verify(notificationRepository).findByRecipientId(eq(userId), any(Pageable.class));
            verify(notificationConversionService).toNotificationDTO(notification);
        }

        @Test
        @DisplayName("Should handle ascending sort direction")
        void shouldHandleAscendingSort() {
            // Arrange
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.findByRecipientId(eq(userId), any(Pageable.class)))
                    .thenReturn(Page.empty());

            // Act
            notificationService.getNotificationsByRecipient(userId, 0, 10, "createdAt", "asc");

            // Assert
            ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
            verify(notificationRepository).findByRecipientId(eq(userId), pageableCaptor.capture());

            Sort.Order order = pageableCaptor.getValue().getSort().iterator().next();
            assertEquals(Sort.Direction.ASC, order.getDirection());
        }

        @Test
        @DisplayName("Should throw UserNotFound when user doesn't exist")
        void shouldThrowUserNotFound() {
            // Arrange
            when(userRepository.existsById(userId)).thenReturn(false);

            // Act & Assert
            UserNotFound exception = assertThrows(UserNotFound.class, () ->
                    notificationService.getNotificationsByRecipient(userId, 0, 10, "createdAt", "desc"));

            assertEquals("User does not Exist", exception.getMessage());
            verify(notificationRepository, never()).findByRecipientId(any(), any());
        }

        @Test
        @DisplayName("Should handle empty notification list")
        void shouldHandleEmptyNotifications() {
            // Arrange
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.findByRecipientId(eq(userId), any(Pageable.class)))
                    .thenReturn(Page.empty());

            // Act
            Page<NotificationDTO> result = notificationService.getNotificationsByRecipient(
                    userId, 0, 10, "createdAt", "desc");

            // Assert
            assertTrue(result.isEmpty());
            assertEquals(0, result.getTotalElements());
        }

        @Test
        @DisplayName("Should handle case-insensitive sort direction")
        void shouldHandleCaseInsensitiveSortDirection() {
            // Arrange
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.findByRecipientId(eq(userId), any(Pageable.class)))
                    .thenReturn(Page.empty());

            // Act
            notificationService.getNotificationsByRecipient(userId, 0, 10, "createdAt", "DESC");

            // Assert
            ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
            verify(notificationRepository).findByRecipientId(eq(userId), pageableCaptor.capture());

            Sort.Order order = pageableCaptor.getValue().getSort().iterator().next();
            assertEquals(Sort.Direction.DESC, order.getDirection());
        }
    }

    @Nested
    @DisplayName("getUnreadNotificationCount Tests")
    class GetUnreadNotificationCountTests {

        @Test
        @DisplayName("Should return correct unread count")
        void shouldReturnUnreadCount() {
            // Arrange
            when(userRepository.existsById(userId)).thenReturn(true);
            when(unreadCounter.getCount(userId)).thenReturn(5);

            // Act
            int count = notificationService.getUnreadNotificationCount(userId);

            // Assert
            assertEquals(5, count);
            verify(userRepository).existsById(userId);
            verify(unreadCounter).getCount(userId);
            verify(notificationRepository, never()).countByRecipientIdAndStatus(any(), any());
        }

        @Test
        @DisplayName("Should return zero when no unread notifications")
        void shouldReturnZeroWhenNoUnread() {
            // Arrange
            when(userRepository.existsById(userId)).thenReturn(true);
            when(unreadCounter.getCount(userId)).thenReturn(0);

            // Act
            int count = notificationService.getUnreadNotificationCount(userId);

            // Assert
            assertEquals(0, count);
        }

        @Test
        @DisplayName("Should throw UserNotFound when user doesn't exist")
        void shouldThrowUserNotFoundForCount() {
            // Arrange
            when(userRepository.existsById(userId)).thenReturn(false);

            // Act & Assert
            assertThrows(UserNotFound.class, () ->
                    notificationService.getUnreadNotificationCount(userId));

            verify(unreadCounter, never()).getCount(any());
        }
    }

    @Nested
    @DisplayName("markAsRead Tests")
    class MarkAsReadTests {

        @Test
        @DisplayName("Should mark notification as read successfully")
        void shouldMarkAsReadSuccessfully() {
            // Arrange
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.findById(notificationId)).thenReturn(Optional.of(notification));
            when(notificationRepository.markAsRead(notificationId)).thenReturn(1);
            when(unreadCounter.getCount(userId)).thenReturn(3);

            // Act
            boolean result = notificationService.markAsRead(userId, notificationId);

            // Assert
            assertTrue(result);
            verify(notificationRepository).markAsRead(notificationId);
            verify(unreadCounter).decrement(userId);
            verify(webSocketService).sendNotificationCountUpdate(userId, 3);
        }

        @Test
        @DisplayName("Should return false when notification already read")
        void shouldReturnFalseWhenAlreadyRead() {
            // Arrange
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.findById(notificationId)).thenReturn(Optional.of(notification));
            when(notificationRepository.markAsRead(notificationId)).thenReturn(0);

            // Act
            boolean result = notificationService.markAsRead(userId, notificationId);

            // Assert
            assertFalse(result);
            verify(webSocketService, never()).sendNotificationCountUpdate(any(), anyLong());
        }

        @Test
        @DisplayName("Should return false when notification belongs to different user")
        void shouldReturnFalseWhenDifferentUser() {
            // Arrange
            UUID differentUserId = UUID.randomUUID();
            notification.setRecipientId(differentUserId);

            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.findById(notificationId)).thenReturn(Optional.of(notification));

            // Act
            boolean result = notificationService.markAsRead(userId, notificationId);

            // Assert
            assertFalse(result);
            verify(notificationRepository, never()).markAsRead(any());
            verify(webSocketService, never()).sendNotificationCountUpdate(any(), anyLong());
        }

        @Test
        @DisplayName("Should throw NotificationNotFound when notification doesn't exist")
        void shouldThrowNotificationNotFound() {
            // Arrange
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.findById(notificationId)).thenReturn(Optional.empty());

            // Act & Assert
            NotificationNotFound exception = assertThrows(NotificationNotFound.class, () ->
                    notificationService.markAsRead(userId, notificationId));

            assertEquals("Notification does not exist", exception.getMessage());
        }

        @Test
        @DisplayName("Should throw UserNotFound when user doesn't exist")
        void shouldThrowUserNotFoundForMarkAsRead() {
            // Arrange
            when(userRepository.existsById(userId)).thenReturn(false);

            // Act & Assert
            assertThrows(UserNotFound.class, () ->
                    notificationService.markAsRead(userId, notificationId));
        }
    }

    @Nested
    @DisplayName("markAllRead Tests")
    class MarkAllReadTests {

        @Test
        @DisplayName("Should mark all notifications as read successfully")
        void shouldMarkAllAsReadSuccessfully() {
            // Arrange
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.markAllAsRead(userId)).thenReturn(5);
            when(unreadCounter.getCount(userId)).thenReturn(0);

            // Act
            boolean result = notificationService.markAllRead(userId);

            // Assert
            assertTrue(result);
            verify(notificationRepository).markAllAsRead(userId);
            verify(unreadCounter).reset(userId);
            verify(webSocketService).sendNotificationCountUpdate(userId, 0);
        }

        @Test
        @DisplayName("Should return false when no unread notifications")
        void shouldReturnFalseWhenNoUnread() {
            // Arrange
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.markAllAsRead(userId)).thenReturn(0);

            // Act
            boolean result = notificationService.markAllRead(userId);

            // Assert
            assertFalse(result);
            verify(webSocketService, never()).sendNotificationCountUpdate(any(), anyLong());
        }

        @Test
        @DisplayName("Should throw UserNotFound when user doesn't exist")
        void shouldThrowUserNotFoundForMarkAllRead() {
            // Arrange
            when(userRepository.existsById(userId)).thenReturn(false);

            // Act & Assert
            assertThrows(UserNotFound.class, () ->
                    notificationService.markAllRead(userId));
        }
    }

    @Nested
    @DisplayName("deleteNotification Tests")
    class DeleteNotificationTests {

        @Test
        @DisplayName("Should delete notification successfully")
        void shouldDeleteSuccessfully() {
            // Arrange
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.findById(notificationId)).thenReturn(Optional.of(notification));
            when(unreadCounter.getCount(userId)).thenReturn(2);

            // Act
            boolean result = notificationService.deleteNotification(userId, notificationId);

            // Assert
            assertTrue(result);
            verify(notificationRepository).deleteByNotificationId(notificationId);
            verify(unreadCounter).decrement(userId);
            verify(webSocketService).sendNotificationCountUpdate(userId, 2);
        }

        @Test
        @DisplayName("Should return false when notification belongs to different user")
        void shouldReturnFalseWhenDifferentUserDelete() {
            // Arrange
            UUID differentUserId = UUID.randomUUID();
            notification.setRecipientId(differentUserId);

            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.findById(notificationId)).thenReturn(Optional.of(notification));

            // Act
            boolean result = notificationService.deleteNotification(userId, notificationId);

            // Assert
            assertFalse(result);
            verify(notificationRepository, never()).deleteByNotificationId(any());
            verify(webSocketService, never()).sendNotificationCountUpdate(any(), anyLong());
        }

        @Test
        @DisplayName("Should throw NotificationNotFound when notification doesn't exist")
        void shouldThrowNotificationNotFoundForDelete() {
            // Arrange
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.findById(notificationId)).thenReturn(Optional.empty());

            // Act & Assert
            NotificationNotFound exception = assertThrows(NotificationNotFound.class, () ->
                    notificationService.deleteNotification(userId, notificationId));

            assertEquals("Notification does not exist", exception.getMessage());
        }

        @Test
        @DisplayName("Should delete and update count even if notification was read")
        void shouldDeleteReadNotification() {
            // Arrange
            notification.setStatus(NotificationStatus.READ);
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.findById(notificationId)).thenReturn(Optional.of(notification));
            when(unreadCounter.getCount(userId)).thenReturn(0);

            // Act
            boolean result = notificationService.deleteNotification(userId, notificationId);

            // Assert
            assertTrue(result);
            verify(notificationRepository).deleteByNotificationId(notificationId);
            verify(unreadCounter, never()).decrement(any());
            verify(webSocketService).sendNotificationCountUpdate(userId, 0);
        }
    }
}
