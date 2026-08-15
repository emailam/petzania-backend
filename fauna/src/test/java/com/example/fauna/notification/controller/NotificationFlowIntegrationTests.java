package com.example.fauna.notification.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.example.fauna.activity.model.dto.ShareActivityDTO;
import com.example.fauna.activity.model.dto.UpdateActivityReactionDTO;
import com.example.fauna.activity.model.enums.ActivityReactionType;
import com.example.fauna.activity.model.enums.ActivityType;
import com.example.fauna.notification.model.NotificationPayloadKeys;
import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.model.enums.NotificationStatus;
import com.example.fauna.notification.model.enums.NotificationType;
import com.example.fauna.notification.repository.NotificationRepository;
import com.example.fauna.partner.model.dto.CreatePartnerRequestDTO;
import com.example.fauna.partner.model.enums.PartnerRequestStatus;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.partner.repository.PetPartnerRequestRepository;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.social.repository.FollowRepository;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end: domain actions (follow / react / partner) actually persist notifications,
 * and best-effort vs strict failure behavior at the DB boundary.
 */
@AutoConfigureMockMvc(addFilters = false)
class NotificationFlowIntegrationTests extends IntegrationTestBase {

    @Autowired private UserRepository userRepository;
    @Autowired private PetRepository petRepository;
    @Autowired private FollowRepository followRepository;
    @Autowired private PetPartnerRequestRepository partnerRequestRepository;
    @Autowired private PetMatchRepository petMatchRepository;

    @SpyBean private NotificationRepository notificationRepository;

    @AfterEach
    void restoreNotificationSave() {
        Mockito.reset(notificationRepository);
    }

    private User createUser(String name) {
        return userRepository.save(TestDataUtil.createTestUser(name));
    }

    private Pet createPet(UUID ownerId, String petName, Gender gender) {
        return petRepository.save(TestDataUtil.createTestPet(
                ownerId, petName, PetSpecies.DOG, gender, 24));
    }

    private void authAs(User user) {
        UserPrincipal principal = new UserPrincipal(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private List<Notification> inbox(UUID recipientId) {
        return notificationRepository.findByRecipientId(recipientId, Pageable.unpaged()).getContent();
    }

    @Test
    @DisplayName("Follow creates NEW_FOLLOWER for followed user; mark-read then list shows READ")
    void follow_createsNewFollowerNotification_andMarkReadShowsInInbox() throws Exception {
        User follower = createUser("flowFollower");
        User followed = createUser("flowFollowed");

        authAs(follower);
        mockMvc.perform(post("/api/friends/follow/{userId}", followed.getUserId()))
                .andExpect(status().isCreated());

        List<Notification> forFollowed = inbox(followed.getUserId());
        assertEquals(1, forFollowed.size());
        Notification n = forFollowed.getFirst();
        assertEquals(NotificationType.NEW_FOLLOWER, n.getType());
        assertEquals(follower.getUserId(), n.getInitiatorId());
        assertEquals(NotificationStatus.UNREAD, n.getStatus());
        assertTrue(n.getPayload() == null || n.getPayload().isEmpty());
        assertTrue(n.getMessage().contains(follower.getUsername()));
        assertTrue(inbox(follower.getUserId()).isEmpty());

        authAs(followed);
        mockMvc.perform(put("/api/notifications/mark-read/{notificationId}", n.getNotificationId()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].status", is("READ")))
                .andExpect(jsonPath("$.content[0].type", is("NEW_FOLLOWER")))
                .andExpect(jsonPath("$.content[0].payload.alreadyFollowing", is(false)));
    }

    @Test
    @DisplayName("React on another's activity creates ACTIVITY_REACTION; self-react does not")
    void react_notifiesAuthor_butSelfReactDoesNot() throws Exception {
        User author = createUser("reactAuthor");
        User reactor = createUser("reactOther");
        Pet subject = createPet(author.getUserId(), "AuthorPet", Gender.MALE);
        createPet(author.getUserId(), "AuthorPet2", Gender.FEMALE);

        authAs(author);
        String shared = mockMvc.perform(post("/api/activities/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ShareActivityDTO.builder()
                                .type(ActivityType.NEW_PET)
                                .subjectPetId(subject.getPetId())
                                .build())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID activityId = UUID.fromString(objectMapper.readTree(shared).get("activityId").asText());

        authAs(author);
        mockMvc.perform(put("/api/activities/{activityId}/reactions", activityId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateActivityReactionDTO.builder()
                                .reactionType(ActivityReactionType.LIKE)
                                .build())))
                .andExpect(status().isOk());
        assertTrue(inbox(author.getUserId()).isEmpty());

        authAs(reactor);
        mockMvc.perform(put("/api/activities/{activityId}/reactions", activityId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateActivityReactionDTO.builder()
                                .reactionType(ActivityReactionType.LOVE)
                                .build())))
                .andExpect(status().isOk());

        List<Notification> forAuthor = inbox(author.getUserId());
        assertEquals(1, forAuthor.size());
        Notification n = forAuthor.getFirst();
        assertEquals(NotificationType.ACTIVITY_REACTION, n.getType());
        assertEquals(reactor.getUserId(), n.getInitiatorId());
        assertEquals(activityId, UUID.fromString(n.getPayload().get(NotificationPayloadKeys.ACTIVITY_ID).toString()));
        assertEquals("LOVE", n.getPayload().get(NotificationPayloadKeys.REACTION_TYPE).toString());
        assertTrue(inbox(reactor.getUserId()).isEmpty());
    }

    @Test
    @DisplayName("Partner request notifies target; accept creates two MATCH notifs; end notifies other owner")
    void partnerFlow_requestAcceptEnd_createCorrectNotifications() throws Exception {
        User u1 = createUser("partnerOwner1");
        User u2 = createUser("partnerOwner2");
        Pet p1 = createPet(u1.getUserId(), "Rex", Gender.MALE);
        Pet p2 = createPet(u2.getUserId(), "Bella", Gender.FEMALE);

        authAs(u1);
        String reqBody = mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(p1.getPetId(), p2.getPetId()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID requestId = UUID.fromString(objectMapper.readTree(reqBody).get("requestId").asText());

        List<Notification> u2AfterRequest = inbox(u2.getUserId());
        assertEquals(1, u2AfterRequest.size());
        Notification requestNotif = u2AfterRequest.getFirst();
        assertEquals(NotificationType.PET_PARTNER_REQUEST, requestNotif.getType());
        assertEquals(u1.getUserId(), requestNotif.getInitiatorId());
        assertEquals(requestId.toString(), requestNotif.getPayload().get(NotificationPayloadKeys.REQUEST_ID).toString());
        assertEquals(p1.getPetId().toString(), requestNotif.getPayload().get(NotificationPayloadKeys.PET_ID).toString());
        assertTrue(inbox(u1.getUserId()).isEmpty());

        authAs(u2);
        JsonNode targetInbox = notificationPage();
        JsonNode actionableRequest = requestNotification(targetInbox, requestId);
        assertEquals("PENDING", actionableRequest.path("payload").path("requestStatus").asText());
        UUID requestIdFromClientPayload = UUID.fromString(
                actionableRequest.path("payload").path("requestId").asText());

        mockMvc.perform(post("/api/partner/requests/{id}/accept", requestIdFromClientPayload))
                .andExpect(status().isOk());

        assertEquals("ACCEPTED",
                requestNotification(notificationPage(), requestId).path("payload").path("requestStatus").asText());

        List<Notification> u1AfterAccept = inbox(u1.getUserId()).stream()
                .filter(n -> n.getType() == NotificationType.PET_PARTNER_MATCH)
                .toList();
        List<Notification> u2AfterAccept = inbox(u2.getUserId()).stream()
                .filter(n -> n.getType() == NotificationType.PET_PARTNER_MATCH)
                .toList();
        assertEquals(1, u1AfterAccept.size());
        assertEquals(1, u2AfterAccept.size());

        Notification matchForU1 = u1AfterAccept.getFirst();
        Notification matchForU2 = u2AfterAccept.getFirst();
        assertEquals(u2.getUserId(), matchForU1.getInitiatorId());
        assertEquals(u1.getUserId(), matchForU2.getInitiatorId());
        assertEquals(p2.getPetId().toString(), matchForU1.getPayload().get(NotificationPayloadKeys.PET_ID).toString());
        assertEquals(p1.getPetId().toString(), matchForU2.getPayload().get(NotificationPayloadKeys.PET_ID).toString());
        assertEquals(
                matchForU1.getPayload().get(NotificationPayloadKeys.MATCH_ID).toString(),
                matchForU2.getPayload().get(NotificationPayloadKeys.MATCH_ID).toString());

        authAs(u1);
        String matches = mockMvc.perform(get("/api/partner/matches").param("petId", p1.getPetId().toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        UUID matchId = UUID.fromString(objectMapper.readTree(matches).get(0).get("matchId").asText());

        mockMvc.perform(post("/api/partner/matches/{id}/end", matchId))
                .andExpect(status().isOk());

        List<Notification> endedForU2 = inbox(u2.getUserId()).stream()
                .filter(n -> n.getType() == NotificationType.PET_PARTNER_ENDED)
                .toList();
        assertEquals(1, endedForU2.size());
        assertEquals(u1.getUserId(), endedForU2.getFirst().getInitiatorId());
        assertEquals(matchId.toString(),
                endedForU2.getFirst().getPayload().get(NotificationPayloadKeys.MATCH_ID).toString());
        assertTrue(inbox(u1.getUserId()).stream().noneMatch(n -> n.getType() == NotificationType.PET_PARTNER_ENDED));
    }

    @Test
    @DisplayName("Notification payload drives request rejection and then reports REJECTED")
    void partnerRequest_notificationPayloadCanDriveRejection() throws Exception {
        User sender = createUser("notificationRejectSender");
        User target = createUser("notificationRejectTarget");
        Pet fromPet = createPet(sender.getUserId(), "RejectRex", Gender.MALE);
        Pet toPet = createPet(target.getUserId(), "RejectBella", Gender.FEMALE);

        authAs(sender);
        String requestBody = mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(fromPet.getPetId(), toPet.getPetId()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID requestId = UUID.fromString(objectMapper.readTree(requestBody).get("requestId").asText());

        authAs(target);
        JsonNode actionableRequest = requestNotification(notificationPage(), requestId);
        assertEquals("PENDING", actionableRequest.path("payload").path("requestStatus").asText());
        UUID requestIdFromClientPayload = UUID.fromString(
                actionableRequest.path("payload").path("requestId").asText());

        mockMvc.perform(post("/api/partner/requests/{id}/reject", requestIdFromClientPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("REJECTED")));

        assertEquals("REJECTED",
                requestNotification(notificationPage(), requestId).path("payload").path("requestStatus").asText());
        assertEquals(PartnerRequestStatus.REJECTED,
                partnerRequestRepository.findById(requestId).orElseThrow().getStatus());
        assertEquals(0, petMatchRepository.count());
    }

    @Test
    @DisplayName("When another request wins, the remaining target sees CANCELLED in notifications")
    void partnerRequest_competingRequestNotificationBecomesCancelled() throws Exception {
        User sender = createUser("notificationCancelSender");
        User winningTarget = createUser("notificationCancelWinner");
        User cancelledTarget = createUser("notificationCancelLoser");
        Pet fromPet = createPet(sender.getUserId(), "CancelRex", Gender.MALE);
        Pet winningPet = createPet(winningTarget.getUserId(), "WinningBella", Gender.FEMALE);
        Pet cancelledPet = createPet(cancelledTarget.getUserId(), "CancelledBella", Gender.FEMALE);

        authAs(sender);
        String winningBody = mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(fromPet.getPetId(), winningPet.getPetId()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID winningRequestId = UUID.fromString(objectMapper.readTree(winningBody).get("requestId").asText());
        String cancelledBody = mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(fromPet.getPetId(), cancelledPet.getPetId()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID cancelledRequestId = UUID.fromString(objectMapper.readTree(cancelledBody).get("requestId").asText());

        authAs(winningTarget);
        mockMvc.perform(post("/api/partner/requests/{id}/accept", winningRequestId))
                .andExpect(status().isOk());

        authAs(cancelledTarget);
        assertEquals("CANCELLED", requestNotification(notificationPage(), cancelledRequestId)
                .path("payload").path("requestStatus").asText());
        mockMvc.perform(post("/api/partner/requests/{id}/accept", cancelledRequestId))
                .andExpect(status().isBadRequest());
        assertEquals(PartnerRequestStatus.CANCELLED,
                partnerRequestRepository.findById(cancelledRequestId).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("Best-effort: follow still succeeds when notification persist fails")
    void follow_succeedsWhenNotificationPersistFails() throws Exception {
        User follower = createUser("beFollower");
        User followed = createUser("beFollowed");

        doThrow(new RuntimeException("notif boom"))
                .when(notificationRepository).save(any(Notification.class));

        authAs(follower);
        mockMvc.perform(post("/api/friends/follow/{userId}", followed.getUserId()))
                .andExpect(status().isCreated());

        assertTrue(followRepository.existsByFollowerIdAndFollowedId(follower.getUserId(), followed.getUserId()));
        assertTrue(inbox(followed.getUserId()).isEmpty());
    }

    @Test
    @DisplayName("Strict: partner request rolls back when notification persist fails")
    void partnerRequest_rollsBackWhenNotificationPersistFails() throws Exception {
        User u1 = createUser("strictOwner1");
        User u2 = createUser("strictOwner2");
        Pet p1 = createPet(u1.getUserId(), "StrictRex", Gender.MALE);
        Pet p2 = createPet(u2.getUserId(), "StrictBella", Gender.FEMALE);

        doThrow(new RuntimeException("notif boom"))
                .when(notificationRepository).save(any(Notification.class));

        authAs(u1);
        try {
            mockMvc.perform(post("/api/partner/requests")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(
                                    new CreatePartnerRequestDTO(p1.getPetId(), p2.getPetId()))))
                    .andReturn();
            throw new AssertionError("expected notification persist failure");
        } catch (AssertionError e) {
            throw e;
        } catch (Exception thrown) {
            assertTrue(causedByNotifBoom(thrown), () -> "unexpected: " + thrown);
        }

        assertEquals(0, partnerRequestRepository.count());
        assertTrue(inbox(u2.getUserId()).isEmpty());
    }

    @Test
    @DisplayName("Accept match failure on notify rolls back accept (no MATCH notifs, request stays pending)")
    void partnerAccept_rollsBackWhenNotificationPersistFails() throws Exception {
        User u1 = createUser("accOwner1");
        User u2 = createUser("accOwner2");
        User u3 = createUser("accOwner3");
        Pet p1 = createPet(u1.getUserId(), "AccRex", Gender.MALE);
        Pet p2 = createPet(u2.getUserId(), "AccBella", Gender.FEMALE);
        Pet p3 = createPet(u3.getUserId(), "AccOtherBella", Gender.FEMALE);

        authAs(u1);
        String reqBody = mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(p1.getPetId(), p2.getPetId()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID requestId = UUID.fromString(objectMapper.readTree(reqBody).get("requestId").asText());
        String otherRequestBody = mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(p1.getPetId(), p3.getPetId()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID otherRequestId = UUID.fromString(
                objectMapper.readTree(otherRequestBody).get("requestId").asText());
        assertEquals(1, inbox(u2.getUserId()).size());

        doThrow(new RuntimeException("notif boom"))
                .when(notificationRepository).save(any(Notification.class));

        authAs(u2);
        try {
            mockMvc.perform(post("/api/partner/requests/{id}/accept", requestId)).andReturn();
            throw new AssertionError("expected notification persist failure");
        } catch (AssertionError e) {
            throw e;
        } catch (Exception thrown) {
            assertTrue(causedByNotifBoom(thrown), () -> "unexpected: " + thrown);
        }

        var request = partnerRequestRepository.findById(requestId).orElseThrow();
        assertEquals(PartnerRequestStatus.PENDING, request.getStatus());
        assertEquals(PartnerRequestStatus.PENDING,
                partnerRequestRepository.findById(otherRequestId).orElseThrow().getStatus());
        assertEquals(0, petMatchRepository.count());
        assertTrue(inbox(u1.getUserId()).stream().noneMatch(n -> n.getType() == NotificationType.PET_PARTNER_MATCH));
        assertTrue(inbox(u2.getUserId()).stream().noneMatch(n -> n.getType() == NotificationType.PET_PARTNER_MATCH));
    }

    @Test
    @DisplayName("End match failure on notify rolls back endedAt")
    void partnerEnd_rollsBackWhenNotificationPersistFails() throws Exception {
        User u1 = createUser("endRollbackOwner1");
        User u2 = createUser("endRollbackOwner2");
        Pet p1 = createPet(u1.getUserId(), "EndRollbackRex", Gender.MALE);
        Pet p2 = createPet(u2.getUserId(), "EndRollbackBella", Gender.FEMALE);

        authAs(u1);
        String requestBody = mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(p1.getPetId(), p2.getPetId()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID requestId = UUID.fromString(objectMapper.readTree(requestBody).get("requestId").asText());
        authAs(u2);
        mockMvc.perform(post("/api/partner/requests/{id}/accept", requestId))
                .andExpect(status().isOk());
        UUID matchId = petMatchRepository.findActiveByPet(p1.getPetId()).getFirst().getId();

        doThrow(new RuntimeException("notif boom"))
                .when(notificationRepository).save(any(Notification.class));

        authAs(u1);
        try {
            mockMvc.perform(post("/api/partner/matches/{id}/end", matchId)).andReturn();
            throw new AssertionError("expected notification persist failure");
        } catch (AssertionError e) {
            throw e;
        } catch (Exception thrown) {
            assertTrue(causedByNotifBoom(thrown), () -> "unexpected: " + thrown);
        }

        assertTrue(petMatchRepository.findById(matchId).orElseThrow().isActive());
        assertTrue(inbox(u2.getUserId()).stream()
                .noneMatch(notification -> notification.getType() == NotificationType.PET_PARTNER_ENDED));
    }

    private JsonNode notificationPage() throws Exception {
        String body = mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    private JsonNode requestNotification(JsonNode page, UUID requestId) {
        for (JsonNode notification : page.path("content")) {
            if (notification.path("type").asText().equals(NotificationType.PET_PARTNER_REQUEST.name())
                    && notification.path("payload").path("requestId").asText().equals(requestId.toString())) {
                return notification;
            }
        }
        throw new AssertionError("Partner request notification not found: " + requestId);
    }

    private static boolean causedByNotifBoom(Throwable thrown) {
        for (Throwable t = thrown; t != null; t = t.getCause()) {
            if (t.getMessage() != null && t.getMessage().contains("notif boom")) {
                return true;
            }
        }
        return false;
    }
}
