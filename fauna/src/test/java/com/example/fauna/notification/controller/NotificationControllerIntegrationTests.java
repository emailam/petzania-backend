package com.example.fauna.notification.controller;

import com.example.fauna.support.TestDataUtil;
import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.notification.model.enums.NotificationStatus;
import com.example.fauna.notification.model.enums.NotificationType;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna.notification.repository.NotificationRepository;
import com.example.fauna.user.repository.UserRepository;
import com.example.fauna.support.IntegrationTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc(addFilters = false)
public class NotificationControllerIntegrationTests extends IntegrationTestBase {

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private UserRepository userRepository;

    private User testUser;
    private Notification testNotification1;
    private Notification testNotification2;

    @BeforeEach
    void setUp() {
        testUser = userRepository.save(TestDataUtil.createTestUser("testUser"));
        setupSecurityContext(testUser);
        testNotification1 = notificationRepository.save(TestDataUtil.createTestNotification(testUser.getUserId(), NotificationType.NEW_FOLLOWER,
                "Test Notification 1", NotificationStatus.UNREAD, Instant.now().minusSeconds(3600)));
        testNotification2 = notificationRepository.save(TestDataUtil.createTestNotification(testUser.getUserId(), NotificationType.PET_PARTNER_MATCH,
                "Test Notification 2", NotificationStatus.READ, Instant.now().minusSeconds(1800)));
    }

    @Test
    void testGetUserNotifications_DefaultPagination() throws Exception {
        mockMvc.perform(get("/api/notifications")
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements", is(2)))
                .andExpect(jsonPath("$.size", is(10)))
                .andExpect(jsonPath("$.number", is(0)))
                .andExpect(jsonPath("$.content[0].message", is("Test Notification 2")))// Most recent first
                .andExpect(jsonPath("$.content[0].recipientId", is(testUser.getUserId().toString())))
                .andExpect(jsonPath("$.content[0].type", is(NotificationType.PET_PARTNER_MATCH.toString())))
                .andExpect(jsonPath("$.content[0].status", is(NotificationStatus.READ.toString())))
                // DB truncates Instant nanos; assert presence rather than exact toString()
                .andExpect(jsonPath("$.content[0].createdAt").exists())
                .andExpect(jsonPath("$.content[1].message", is("Test Notification 1")));
    }

    @Test
    void testGetUserNotifications_CustomPagination() throws Exception {
        mockMvc.perform(get("/api/notifications")
                        .param("page", "0")
                        .param("size", "1")
                        .param("sortBy", "createdAt")
                        .param("direction", "asc")
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.totalElements", is(2)))
                .andExpect(jsonPath("$.size", is(1)))
                .andExpect(jsonPath("$.content[0].message", is("Test Notification 1"))); // Oldest first
    }


    @Test
    void testGetUserNotifications_NoNotifications() throws Exception {
        // Delete all notifications
        notificationRepository.deleteAll();

        mockMvc.perform(get("/api/notifications")
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isNoContent());
    }

    @Test
    void testHasUnreadViaSync_Success() throws Exception {
        mockMvc.perform(get("/api/notifications/sync")
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasNew").value(true));
    }

    @Test
    void testGetUserNotifications_SortByStatus() throws Exception {
        mockMvc.perform(get("/api/notifications")
                        .param("sortBy", "status")
                        .param("direction", "asc")
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status", is("READ")))
                .andExpect(jsonPath("$.content[1].status", is("UNREAD")));
    }

    @Test
    void testGetUserNotifications_LargePageSize() throws Exception {
        // Create many notifications
        IntStream.range(0, 50).forEach(i -> {
            notificationRepository.save(TestDataUtil.createTestNotification(
                    testUser.getUserId(),
                    NotificationType.NEW_FOLLOWER,
                    "Notification " + i,
                    NotificationStatus.UNREAD,
                    Instant.now().minusSeconds(i * 60)
            ));
        });

        mockMvc.perform(get("/api/notifications")
                        .param("size", "100")
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(52))) // 50 + 2 original
                .andExpect(jsonPath("$.size", is(100)));
    }

    @Test
    void testNoAuthentication() throws Exception {
        SecurityContextHolder.clearContext();

        mockMvc.perform(get("/api/notifications")
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isNotFound());
    }


    @Test
    void testHasUnreadViaSync_ZeroAfterMarkAllRead() throws Exception {
        // Mark all as read
        mockMvc.perform(put("/api/notifications/mark-all-read")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/notifications/sync")
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasNew").value(false));
    }

    @Test
    void testHasUnreadViaSync_Multiple() throws Exception {
        // Add more unread notifications
        IntStream.range(0, 5).forEach(i -> {
            notificationRepository.save(TestDataUtil.createTestNotification(
                    testUser.getUserId(),
                    NotificationType.NEW_FOLLOWER,
                    "Unread " + i,
                    NotificationStatus.UNREAD,
                    Instant.now()
            ));
        });

        mockMvc.perform(get("/api/notifications/sync")
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasNew").value(true));
        assertEquals(6, notificationRepository.countByRecipientIdAndStatus(
                testUser.getUserId(), NotificationStatus.UNREAD));
    }


    @Test
    void testMarkAsRead_Success() throws Exception {
        mockMvc.perform(put("/api/notifications/mark-read/{notificationId}", testNotification1.getNotificationId())
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(content().string("Notification marked as read"));

        // Verify notification was marked as read
        Notification updatedNotification = notificationRepository.findById(testNotification1.getNotificationId()).orElseThrow();
        assertEquals(NotificationStatus.READ, updatedNotification.getStatus());
    }


    @Test
    void testMarkAsRead_NotificationNotFound() throws Exception {
        UUID nonExistentId = UUID.randomUUID();

        mockMvc.perform(put("/api/notifications/mark-read/{notificationId}", nonExistentId)
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isNotFound());
    }

    @Test
    void testMarkAsRead_UnauthorizedAccess() throws Exception {
        // Create another user and notification
        User anotherUser = User.builder()
                .username("anotheruser111")
                .email("another@example.com")
                .password("Password123#")
                .verified(true)
                .isBlocked(false)
                .build();
        anotherUser = userRepository.save(anotherUser);

        Notification anotherNotification = Notification.builder()
                .recipientId(anotherUser.getUserId())
                .initiatorId(anotherUser.getUserId())
                .type(NotificationType.PET_PARTNER_MATCH)
                .message("Another user's notification")
                .status(NotificationStatus.UNREAD)
                .build();
        anotherNotification = notificationRepository.save(anotherNotification);

        mockMvc.perform(put("/api/notifications/mark-read/{notificationId}", anotherNotification.getNotificationId())
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Notification not found or already read"));
    }

    @Test
    void testMarkAllRead_Success() throws Exception {
        mockMvc.perform(put("/api/notifications/mark-all-read")
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(content().string("All notifications marked as read"));

        // Verify all notifications are read
        long unreadCount = notificationRepository.countByRecipientIdAndStatus(testUser.getUserId(), NotificationStatus.UNREAD);
        assertEquals(0, unreadCount);
    }

    @Test
    void testMarkAllRead_NoUnreadNotifications() throws Exception {
        // Seed with only READ notifications so mark-all-read finds nothing unread
        notificationRepository.deleteAll();
        notificationRepository.save(TestDataUtil.createTestNotification(testUser.getUserId(), NotificationType.NEW_FOLLOWER,
                "Already read", NotificationStatus.READ, Instant.now()));

        mockMvc.perform(put("/api/notifications/mark-all-read")
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isBadRequest())
                .andExpect(content().string("There are no unread notifications"));
    }

    @Test
    void testDeleteNotification_Success() throws Exception {
        mockMvc.perform(delete("/api/notifications/{notificationId}", testNotification1.getNotificationId())
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(content().string("Notification deleted successfully"));

        // Verify notification was deleted
        assertFalse(notificationRepository.existsById(testNotification1.getNotificationId()));
    }

    @Test
    void testDeleteNotification_NotificationNotFound() throws Exception {
        UUID nonExistentId = UUID.randomUUID();

        mockMvc.perform(delete("/api/notifications/{notificationId}", nonExistentId)
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isNotFound());
    }

    @Test
    void testDeleteNotification_UnauthorizedAccess() throws Exception {
        // Create another user and notification
        User anotherUser = User.builder()
                .username("anotheruser2")
                .email("another2@example.com")
                .password("Password123#")
                .verified(true).isBlocked(false).build();
        anotherUser = userRepository.save(anotherUser);

        Notification anotherNotification = Notification.builder()
                .recipientId(anotherUser.getUserId())
                .initiatorId(anotherUser.getUserId())
                .type(NotificationType.NEW_FOLLOWER)
                .message("Another user's notification for deletion test")
                .status(NotificationStatus.UNREAD)
                .build();
        anotherNotification = notificationRepository.save(anotherNotification);

        mockMvc.perform(delete("/api/notifications/{notificationId}", anotherNotification.getNotificationId())
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Notification not found"));
    }

    @Test
    void testInvalidUUIDFormat() throws Exception {
        mockMvc.perform(put("/api/notifications/mark-read/invalid-uuid")
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isBadRequest());
    }

    @Test
    void testNegativePaginationParameters() throws Exception {
        mockMvc.perform(get("/api/notifications")
                        .param("page", "-1")
                        .param("size", "-5")
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isBadRequest());
    }

    @Test
    void testInvalidSortDirection() throws Exception {
        mockMvc.perform(get("/api/notifications")
                        .param("direction", "invalid")
                        .contentType(MediaType.APPLICATION_JSON))
                .andDo(print())
                .andExpect(status().isOk()) // Should default to ascending
                .andExpect(jsonPath("$.content[0].message", is("Test Notification 1"))); // Oldest first
    }

    public void setupSecurityContext(User user) {
        UserPrincipal userPrincipal = new UserPrincipal(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        userPrincipal,
                        null,
                        userPrincipal.getAuthorities()
                )
        );
    }

}
