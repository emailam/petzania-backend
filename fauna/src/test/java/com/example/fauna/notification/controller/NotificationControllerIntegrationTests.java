package com.example.fauna.notification.controller;

import com.example.fauna.activity.model.entity.Activity;
import com.example.fauna.activity.model.enums.ActivityType;
import com.example.fauna.activity.repository.ActivityRepository;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.notification.model.enums.NotificationStatus;
import com.example.fauna.notification.model.enums.NotificationType;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna.notification.repository.NotificationRepository;
import com.example.fauna.partner.model.entity.PetPartnerRequest;
import com.example.fauna.partner.model.enums.PartnerRequestStatus;
import com.example.fauna.partner.repository.PetPartnerRequestRepository;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.social.model.entity.Follow;
import com.example.fauna.social.repository.FollowRepository;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc(addFilters = false)
public class NotificationControllerIntegrationTests extends IntegrationTestBase {

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FollowRepository followRepository;

    @Autowired
    private ActivityRepository activityRepository;

    @Autowired
    private PetRepository petRepository;

    @Autowired
    private PetPartnerRequestRepository petPartnerRequestRepository;

    private User testUser;
    private Notification testNotification1;
    private Notification testNotification2;

    @BeforeEach
    void setUp() {
        testUser = userRepository.save(TestDataUtil.createTestUser("testUser"));
        setupSecurityContext(testUser);
        testNotification1 = notificationRepository.save(TestDataUtil.createTestNotification(testUser.getUserId(), NotificationType.NEW_FOLLOWER,
                "Test Notification 1", NotificationStatus.UNREAD, Instant.now().minusSeconds(3600)));
        testNotification2 = notificationRepository.save(TestDataUtil.createTestNotification(testUser.getUserId(), NotificationType.ACTIVITY_REACTION,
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
                .andExpect(jsonPath("$.content[0].type", is(NotificationType.ACTIVITY_REACTION.toString())))
                .andExpect(jsonPath("$.content[0].status", is(NotificationStatus.READ.toString())))
                // DB truncates Instant nanos; assert presence rather than exact toString()
                .andExpect(jsonPath("$.content[0].createdAt").exists())
                .andExpect(jsonPath("$.content[0].entityId").doesNotExist())
                .andExpect(jsonPath("$.content[0].payload").exists())
                .andExpect(jsonPath("$.content[1].message", is("Test Notification 1")));
    }

    @Test
    void hasUnreadNotifications_returnsTrueForCurrentUser() throws Exception {
        mockMvc.perform(get("/api/notifications/has-unread"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasUnread").value(true));
    }

    @Test
    void hasUnreadNotifications_ignoresOtherUsersNotifications() throws Exception {
        testNotification1.setStatus(NotificationStatus.READ);
        notificationRepository.save(testNotification1);
        User other = userRepository.save(TestDataUtil.createTestUser("otherUnreadUser"));
        notificationRepository.save(TestDataUtil.createTestNotification(
                other.getUserId(),
                NotificationType.NEW_FOLLOWER,
                "Unread for another user",
                NotificationStatus.UNREAD,
                Instant.now()));

        mockMvc.perform(get("/api/notifications/has-unread"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasUnread").value(false));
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
        assertFalse(notificationRepository.findAll().stream()
                .filter(n -> n.getRecipientId().equals(testUser.getUserId()))
                .anyMatch(n -> n.getStatus() == NotificationStatus.UNREAD));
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

    @Test
    void inbox_enrichesFollowAlreadyFollowingFalseThenTrue() throws Exception {
        notificationRepository.deleteAll();
        User follower = userRepository.save(TestDataUtil.createTestUser("followerUser"));
        notificationRepository.save(Notification.builder()
                .recipientId(testUser.getUserId())
                .initiatorId(follower.getUserId())
                .type(NotificationType.NEW_FOLLOWER)
                .message(follower.getUsername() + " started following you")
                .status(NotificationStatus.UNREAD)
                .payload(new java.util.HashMap<>())
                .createdAt(Instant.now())
                .build());

        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].type", is("NEW_FOLLOWER")))
                .andExpect(jsonPath("$.content[0].initiatorId", is(follower.getUserId().toString())))
                .andExpect(jsonPath("$.content[0].payload.alreadyFollowing", is(false)))
                .andExpect(jsonPath("$.content[0].imageUrl").value(nullValue()));

        followRepository.save(Follow.builder()
                .followerId(testUser.getUserId())
                .followedId(follower.getUserId())
                .createdAt(Instant.now())
                .build());

        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].payload.alreadyFollowing", is(true)));
    }

    @Test
    void inbox_enrichesPartnerPayloadsAndReaction() throws Exception {
        notificationRepository.deleteAll();
        UUID matchId = UUID.randomUUID();
        UUID endedMatchId = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        User initiator = userRepository.save(TestDataUtil.createTestUser("payloadInitiator"));
        Pet pet = petRepository.save(TestDataUtil.createTestPet(
                initiator.getUserId(), "Luna", PetSpecies.DOG, Gender.FEMALE, 24));
        Pet recipientPet = petRepository.save(TestDataUtil.createTestPet(
                testUser.getUserId(), "Max", PetSpecies.DOG, Gender.MALE, 18));
        PetPartnerRequest request = petPartnerRequestRepository.save(PetPartnerRequest.builder()
                .fromPetId(pet.getPetId())
                .toPetId(recipientPet.getPetId())
                .fromOwnerId(initiator.getUserId())
                .toOwnerId(testUser.getUserId())
                .status(PartnerRequestStatus.PENDING)
                .build());

        java.util.Map<String, Object> requestPayload = new java.util.HashMap<>();
        requestPayload.put("requestId", request.getId());
        requestPayload.put("petId", pet.getPetId());
        notificationRepository.save(Notification.builder()
                .recipientId(testUser.getUserId())
                .initiatorId(initiator.getUserId())
                .type(NotificationType.PET_PARTNER_REQUEST)
                .message("Luna wants to be partners with Max")
                .status(NotificationStatus.UNREAD)
                .payload(requestPayload)
                .createdAt(Instant.now().minusSeconds(40))
                .build());

        java.util.Map<String, Object> matchPayload = new java.util.HashMap<>();
        matchPayload.put("matchId", matchId);
        matchPayload.put("petId", pet.getPetId());
        notificationRepository.save(Notification.builder()
                .recipientId(testUser.getUserId())
                .initiatorId(initiator.getUserId())
                .type(NotificationType.PET_PARTNER_MATCH)
                .message("Max is now partners with Luna")
                .status(NotificationStatus.UNREAD)
                .payload(matchPayload)
                .createdAt(Instant.now().minusSeconds(30))
                .build());

        java.util.Map<String, Object> endedPayload = new java.util.HashMap<>();
        endedPayload.put("matchId", endedMatchId);
        endedPayload.put("petId", pet.getPetId());
        notificationRepository.save(Notification.builder()
                .recipientId(testUser.getUserId())
                .initiatorId(initiator.getUserId())
                .type(NotificationType.PET_PARTNER_ENDED)
                .message("Luna and Max are no longer partners")
                .status(NotificationStatus.UNREAD)
                .payload(endedPayload)
                .createdAt(Instant.now().minusSeconds(20))
                .build());

        java.util.Map<String, Object> reactionPayload = new java.util.HashMap<>();
        reactionPayload.put("activityId", activityId);
        reactionPayload.put("reactionType", "LOVE");
        notificationRepository.save(Notification.builder()
                .recipientId(testUser.getUserId())
                .initiatorId(initiator.getUserId())
                .type(NotificationType.ACTIVITY_REACTION)
                .message(initiator.getUsername() + " reacted to your activity")
                .status(NotificationStatus.UNREAD)
                .payload(reactionPayload)
                .createdAt(Instant.now().minusSeconds(10))
                .build());

        mockMvc.perform(get("/api/notifications").param("sortBy", "createdAt").param("direction", "asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(4)))
                .andExpect(jsonPath("$.content[0].type", is("PET_PARTNER_REQUEST")))
                .andExpect(jsonPath("$.content[0].payload.requestId", is(request.getId().toString())))
                .andExpect(jsonPath("$.content[0].payload.petId", is(pet.getPetId().toString())))
                .andExpect(jsonPath("$.content[0].payload.requestStatus", is("PENDING")))
                .andExpect(jsonPath("$.content[0].imageUrl").value(nullValue()))
                .andExpect(jsonPath("$.content[1].type", is("PET_PARTNER_MATCH")))
                .andExpect(jsonPath("$.content[1].payload.matchId", is(matchId.toString())))
                .andExpect(jsonPath("$.content[1].payload.alreadyShared", is(false)))
                .andExpect(jsonPath("$.content[2].type", is("PET_PARTNER_ENDED")))
                .andExpect(jsonPath("$.content[2].payload.alreadyShared", is(false)))
                .andExpect(jsonPath("$.content[3].type", is("ACTIVITY_REACTION")))
                .andExpect(jsonPath("$.content[3].payload.activityId", is(activityId.toString())))
                .andExpect(jsonPath("$.content[3].payload.reactionType", is("LOVE")))
                .andExpect(jsonPath("$.content[*].entityId").doesNotExist());
    }

    @Test
    void inbox_requestStatus_liveFlipFromPendingToAccepted() throws Exception {
        notificationRepository.deleteAll();
        User initiator = userRepository.save(TestDataUtil.createTestUser("statusFlipInitiator"));
        Pet fromPet = petRepository.save(TestDataUtil.createTestPet(
                initiator.getUserId(), "Rex", PetSpecies.DOG, Gender.MALE, 20));
        Pet toPet = petRepository.save(TestDataUtil.createTestPet(
                testUser.getUserId(), "Bella", PetSpecies.DOG, Gender.FEMALE, 16));
        PetPartnerRequest request = petPartnerRequestRepository.save(PetPartnerRequest.builder()
                .fromPetId(fromPet.getPetId())
                .toPetId(toPet.getPetId())
                .fromOwnerId(initiator.getUserId())
                .toOwnerId(testUser.getUserId())
                .status(PartnerRequestStatus.PENDING)
                .build());

        java.util.Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("requestId", request.getId());
        payload.put("petId", fromPet.getPetId());
        notificationRepository.save(Notification.builder()
                .recipientId(testUser.getUserId())
                .initiatorId(initiator.getUserId())
                .type(NotificationType.PET_PARTNER_REQUEST)
                .message("Rex wants to be partners with Bella")
                .status(NotificationStatus.UNREAD)
                .payload(payload)
                .createdAt(Instant.now())
                .build());

        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].payload.requestStatus", is("PENDING")));

        request.setStatus(PartnerRequestStatus.ACCEPTED);
        petPartnerRequestRepository.save(request);

        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].payload.requestStatus", is("ACCEPTED")));
    }

    @Test
    void inbox_matchAlreadySharedTrueAfterActivityExists() throws Exception {
        notificationRepository.deleteAll();
        UUID matchId = UUID.randomUUID();
        User initiator = userRepository.save(TestDataUtil.createTestUser("shareInitiator"));
        Pet pet = petRepository.save(TestDataUtil.createTestPet(
                initiator.getUserId(), "SharePet", PetSpecies.DOG, Gender.MALE, 14));

        java.util.Map<String, Object> matchPayload = new java.util.HashMap<>();
        matchPayload.put("matchId", matchId);
        matchPayload.put("petId", pet.getPetId());
        notificationRepository.save(Notification.builder()
                .recipientId(testUser.getUserId())
                .initiatorId(initiator.getUserId())
                .type(NotificationType.PET_PARTNER_MATCH)
                .message("Max is now partners with Luna")
                .status(NotificationStatus.UNREAD)
                .payload(matchPayload)
                .createdAt(Instant.now())
                .build());

        activityRepository.save(Activity.builder()
                .authorId(testUser.getUserId())
                .type(ActivityType.MATCHED)
                .matchId(matchId)
                .subjectPetId(pet.getPetId())
                .partnerPetId(UUID.randomUUID())
                .build());

        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].payload.alreadyShared", is(true)));
    }

    @Test
    void inbox_endedAlreadySharedTrueAfterRelationshipEndedActivity() throws Exception {
        notificationRepository.deleteAll();
        UUID matchId = UUID.randomUUID();
        User initiator = userRepository.save(TestDataUtil.createTestUser("endedShareInitiator"));
        Pet pet = petRepository.save(TestDataUtil.createTestPet(
                initiator.getUserId(), "EndedPet", PetSpecies.CAT, Gender.FEMALE, 12));

        java.util.Map<String, Object> endedPayload = new java.util.HashMap<>();
        endedPayload.put("matchId", matchId);
        endedPayload.put("petId", pet.getPetId());
        notificationRepository.save(Notification.builder()
                .recipientId(testUser.getUserId())
                .initiatorId(initiator.getUserId())
                .type(NotificationType.PET_PARTNER_ENDED)
                .message("A and B are no longer partners")
                .status(NotificationStatus.UNREAD)
                .payload(endedPayload)
                .createdAt(Instant.now())
                .build());

        activityRepository.save(Activity.builder()
                .authorId(testUser.getUserId())
                .type(ActivityType.RELATIONSHIP_ENDED)
                .matchId(matchId)
                .subjectPetId(pet.getPetId())
                .partnerPetId(UUID.randomUUID())
                .build());

        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].payload.alreadyShared", is(true)));
    }

    @Test
    void softDeletedNotification_hiddenFromInbox_andMarkReadReturns404() throws Exception {
        notificationRepository.deleteAll();
        Notification n = notificationRepository.save(Notification.builder()
                .recipientId(testUser.getUserId())
                .initiatorId(testUser.getUserId())
                .type(NotificationType.NEW_FOLLOWER)
                .message("will be deleted")
                .status(NotificationStatus.UNREAD)
                .payload(new java.util.HashMap<>())
                .createdAt(Instant.now())
                .build());
        UUID id = n.getNotificationId();

        mockMvc.perform(delete("/api/notifications/{notificationId}", id))
                .andExpect(status().isOk());

        assertTrue(notificationRepository.findById(id).isEmpty());

        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isNoContent());

        mockMvc.perform(put("/api/notifications/mark-read/{notificationId}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    void markAsRead_alreadyRead_returns400() throws Exception {
        mockMvc.perform(put("/api/notifications/mark-read/{notificationId}", testNotification2.getNotificationId())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Notification not found or already read"));
    }

    @Test
    void inbox_doesNotLeakOtherUsersNotifications() throws Exception {
        notificationRepository.deleteAll();
        User other = userRepository.save(TestDataUtil.createTestUser("otherInboxUser"));
        notificationRepository.save(Notification.builder()
                .recipientId(other.getUserId())
                .initiatorId(testUser.getUserId())
                .type(NotificationType.NEW_FOLLOWER)
                .message("secret for other")
                .status(NotificationStatus.UNREAD)
                .payload(new java.util.HashMap<>())
                .createdAt(Instant.now())
                .build());
        notificationRepository.save(Notification.builder()
                .recipientId(testUser.getUserId())
                .initiatorId(other.getUserId())
                .type(NotificationType.NEW_FOLLOWER)
                .message("mine")
                .status(NotificationStatus.UNREAD)
                .payload(new java.util.HashMap<>())
                .createdAt(Instant.now())
                .build());

        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].message", is("mine")))
                .andExpect(jsonPath("$.content[*].message", not(hasItem("secret for other"))));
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
