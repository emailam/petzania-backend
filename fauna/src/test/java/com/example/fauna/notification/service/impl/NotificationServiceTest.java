package com.example.fauna.notification.service.impl;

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
    private NotificationEnrichmentService notificationEnrichmentService;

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
                .initiatorId(UUID.randomUUID())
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
        @DisplayName("Should return enriched paginated notifications")
        void shouldReturnPaginatedNotifications() {
            when(userRepository.existsById(userId)).thenReturn(true);
            List<Notification> notifications = Arrays.asList(notification);
            Page<Notification> notificationPage = new PageImpl<>(notifications);
            when(notificationRepository.findByRecipientId(eq(userId), any(Pageable.class)))
                    .thenReturn(notificationPage);
            when(notificationEnrichmentService.enrich(userId, notifications))
                    .thenReturn(List.of(notificationDTO));

            Page<NotificationDTO> result = notificationService.getNotificationsByRecipient(
                    userId, 0, 10, "createdAt", "desc");

            assertNotNull(result);
            assertEquals(1, result.getTotalElements());
            assertEquals(notificationDTO, result.getContent().get(0));
            verify(notificationEnrichmentService).enrich(userId, notifications);
        }

        @Test
        @DisplayName("Should handle ascending sort direction")
        void shouldHandleAscendingSort() {
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.findByRecipientId(eq(userId), any(Pageable.class)))
                    .thenReturn(Page.empty());
            when(notificationEnrichmentService.enrich(eq(userId), eq(List.of())))
                    .thenReturn(List.of());

            notificationService.getNotificationsByRecipient(userId, 0, 10, "createdAt", "asc");

            verify(notificationRepository).findByRecipientId(eq(userId), argThat(p ->
                    p.getSort().getOrderFor("createdAt") != null
                            && p.getSort().getOrderFor("createdAt").isAscending()));
        }

        @Test
        @DisplayName("Should throw UserNotFound when user does not exist")
        void shouldThrowUserNotFound() {
            when(userRepository.existsById(userId)).thenReturn(false);

            assertThrows(UserNotFound.class, () ->
                    notificationService.getNotificationsByRecipient(userId, 0, 10, "createdAt", "desc"));
        }

        @Test
        @DisplayName("Should handle empty notifications")
        void shouldHandleEmptyNotifications() {
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.findByRecipientId(eq(userId), any(Pageable.class)))
                    .thenReturn(Page.empty());
            when(notificationEnrichmentService.enrich(eq(userId), eq(List.of())))
                    .thenReturn(List.of());

            Page<NotificationDTO> result = notificationService.getNotificationsByRecipient(
                    userId, 0, 10, "createdAt", "desc");

            assertTrue(result.isEmpty());
        }

        @Test
        @DisplayName("Should handle DESC case-insensitively")
        void shouldHandleDescCaseInsensitive() {
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.findByRecipientId(eq(userId), any(Pageable.class)))
                    .thenReturn(Page.empty());
            when(notificationEnrichmentService.enrich(eq(userId), eq(List.of())))
                    .thenReturn(List.of());

            notificationService.getNotificationsByRecipient(userId, 0, 10, "createdAt", "DESC");

            verify(notificationRepository).findByRecipientId(eq(userId), argThat(p ->
                    p.getSort().getOrderFor("createdAt").isDescending()));
        }
    }

    @Nested
    @DisplayName("hasUnreadNotifications Tests")
    class HasUnreadNotificationsTests {

        @Test
        @DisplayName("Should return whether an unread notification exists")
        void shouldReturnRepositoryResult() {
            when(notificationRepository.existsByRecipientIdAndStatus(userId, NotificationStatus.UNREAD))
                    .thenReturn(true);

            assertTrue(notificationService.hasUnreadNotifications(userId));

            when(notificationRepository.existsByRecipientIdAndStatus(userId, NotificationStatus.UNREAD))
                    .thenReturn(false);
            assertFalse(notificationService.hasUnreadNotifications(userId));
        }
    }

    @Nested
    @DisplayName("markAsRead Tests")
    class MarkAsReadTests {

        @Test
        @DisplayName("Should mark notification as read")
        void shouldMarkAsRead() {
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.findById(notificationId)).thenReturn(Optional.of(notification));
            when(notificationRepository.markAsRead(notificationId)).thenReturn(1);

            assertTrue(notificationService.markAsRead(userId, notificationId));
        }

        @Test
        @DisplayName("Should return false when owner mismatch")
        void shouldReturnFalseWhenOwnerMismatch() {
            when(userRepository.existsById(userId)).thenReturn(true);
            notification.setRecipientId(UUID.randomUUID());
            when(notificationRepository.findById(notificationId)).thenReturn(Optional.of(notification));

            assertFalse(notificationService.markAsRead(userId, notificationId));
            verify(notificationRepository, never()).markAsRead(any());
        }

        @Test
        @DisplayName("Should throw NotificationNotFound when missing")
        void shouldThrowNotificationNotFound() {
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.findById(notificationId)).thenReturn(Optional.empty());

            assertThrows(NotificationNotFound.class, () ->
                    notificationService.markAsRead(userId, notificationId));
        }
    }

    @Nested
    @DisplayName("markAllRead Tests")
    class MarkAllReadTests {

        @Test
        @DisplayName("Should mark all as read")
        void shouldMarkAllRead() {
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.markAllAsRead(userId)).thenReturn(3);

            assertTrue(notificationService.markAllRead(userId));
        }

        @Test
        @DisplayName("Should return false when none unread")
        void shouldReturnFalseWhenNoneUnread() {
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.markAllAsRead(userId)).thenReturn(0);

            assertFalse(notificationService.markAllRead(userId));
        }
    }

    @Nested
    @DisplayName("deleteNotification Tests")
    class DeleteNotificationTests {

        @Test
        @DisplayName("Should delete notification")
        void shouldDeleteNotification() {
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.findById(notificationId)).thenReturn(Optional.of(notification));

            assertTrue(notificationService.deleteNotification(userId, notificationId));
            verify(notificationRepository).deleteByNotificationId(notificationId);
        }

        @Test
        @DisplayName("Should return false when owner mismatch")
        void shouldReturnFalseWhenOwnerMismatch() {
            when(userRepository.existsById(userId)).thenReturn(true);
            notification.setRecipientId(UUID.randomUUID());
            when(notificationRepository.findById(notificationId)).thenReturn(Optional.of(notification));

            assertFalse(notificationService.deleteNotification(userId, notificationId));
            verify(notificationRepository, never()).deleteByNotificationId(any());
        }

        @Test
        @DisplayName("Should throw NotificationNotFound when missing")
        void shouldThrowNotificationNotFoundForDelete() {
            when(userRepository.existsById(userId)).thenReturn(true);
            when(notificationRepository.findById(notificationId)).thenReturn(Optional.empty());

            assertThrows(NotificationNotFound.class, () ->
                    notificationService.deleteNotification(userId, notificationId));
        }
    }
}
