package com.example.fauna.notification.service.impl;

import com.example.fauna.activity.model.entity.Activity;
import com.example.fauna.activity.model.enums.ActivityType;
import com.example.fauna.activity.repository.ActivityRepository;
import com.example.fauna.cloud.service.impl.MediaService;
import com.example.fauna.notification.model.NotificationPayloadKeys;
import com.example.fauna.notification.model.dto.NotificationDTO;
import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.model.enums.NotificationStatus;
import com.example.fauna.notification.model.enums.NotificationType;
import com.example.fauna.notification.service.contract.INotificationConversionService;
import com.example.fauna.partner.model.entity.PetPartnerRequest;
import com.example.fauna.partner.model.enums.PartnerRequestStatus;
import com.example.fauna.partner.repository.PetPartnerRequestRepository;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.social.repository.FollowRepository;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationEnrichmentServiceTest {

    @Mock private INotificationConversionService conversionService;
    @Mock private FollowRepository followRepository;
    @Mock private PetPartnerRequestRepository requestRepository;
    @Mock private ActivityRepository activityRepository;
    @Mock private UserRepository userRepository;
    @Mock private PetRepository petRepository;
    @Mock private MediaService mediaService;

    private NotificationEnrichmentService enrichmentService;
    private UUID recipientId;

    @BeforeEach
    void setUp() {
        enrichmentService = new NotificationEnrichmentService(
                conversionService, followRepository, requestRepository, activityRepository,
                userRepository, petRepository, mediaService);
        recipientId = UUID.randomUUID();
    }

    @Test
    @DisplayName("Empty input returns empty list")
    void emptyInput() {
        assertTrue(enrichmentService.enrich(recipientId, List.of()).isEmpty());
        assertTrue(enrichmentService.enrich(recipientId, null).isEmpty());
    }

    @Test
    @DisplayName("NEW_FOLLOWER alreadyFollowing false and null image when no profile pic")
    void followNotFollowingNoImage() {
        UUID initiator = UUID.randomUUID();
        Notification n = base(NotificationType.NEW_FOLLOWER, initiator, Map.of());
        NotificationDTO dto = toDto(n);
        when(conversionService.toNotificationDTO(n)).thenReturn(dto);
        when(followRepository.findFollowedIdsAmong(eq(recipientId), anyCollection())).thenReturn(Set.of());
        when(userRepository.findAllById(anyCollection())).thenReturn(List.of(
                User.builder().userId(initiator).build()));
        when(mediaService.resolveUrlMap(anyCollection())).thenReturn(Map.of());

        NotificationDTO result = enrichmentService.enrich(recipientId, List.of(n)).getFirst();

        assertEquals(false, result.getPayload().get(NotificationPayloadKeys.ALREADY_FOLLOWING));
        assertNull(result.getImageUrl());
    }

    @Test
    @DisplayName("NEW_FOLLOWER alreadyFollowing true and image from profile pic")
    void followAlreadyFollowingWithImage() {
        UUID initiator = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();
        Notification n = base(NotificationType.NEW_FOLLOWER, initiator, Map.of());
        NotificationDTO dto = toDto(n);
        when(conversionService.toNotificationDTO(n)).thenReturn(dto);
        when(followRepository.findFollowedIdsAmong(eq(recipientId), anyCollection()))
                .thenReturn(Set.of(initiator));
        when(userRepository.findAllById(anyCollection())).thenReturn(List.of(
                User.builder().userId(initiator).profilePictureMediaId(mediaId).build()));
        when(mediaService.resolveUrlMap(anyCollection())).thenReturn(Map.of(mediaId, "https://cdn/u.jpg"));

        NotificationDTO result = enrichmentService.enrich(recipientId, List.of(n)).getFirst();

        assertEquals(true, result.getPayload().get(NotificationPayloadKeys.ALREADY_FOLLOWING));
        assertEquals("https://cdn/u.jpg", result.getImageUrl());
    }

    @Test
    @DisplayName("REQUEST requestStatus from DB")
    void requestStatusFromDb() {
        UUID initiator = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        UUID petId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();

        Map<String, Object> payload = new HashMap<>();
        payload.put(NotificationPayloadKeys.REQUEST_ID, requestId.toString());
        payload.put(NotificationPayloadKeys.PET_ID, petId.toString());
        Notification pending = base(NotificationType.PET_PARTNER_REQUEST, initiator, payload);
        NotificationDTO pendingDto = toDto(pending);
        assertFalse(pendingDto.getPayload().containsKey(NotificationPayloadKeys.REQUEST_STATUS));

        when(conversionService.toNotificationDTO(pending)).thenReturn(pendingDto);
        when(requestRepository.findAllById(anyCollection())).thenReturn(List.of(
                PetPartnerRequest.builder().id(requestId).status(PartnerRequestStatus.ACCEPTED).build()));
        when(petRepository.findAllById(anyCollection())).thenReturn(List.of(
                Pet.builder().petId(petId).myPicturesMediaIds(List.of(mediaId, UUID.randomUUID())).build()));
        when(mediaService.resolveUrlMap(anyCollection())).thenReturn(Map.of(mediaId, "https://cdn/pet.jpg"));

        NotificationDTO result = enrichmentService.enrich(recipientId, List.of(pending)).getFirst();

        assertEquals("ACCEPTED", result.getPayload().get(NotificationPayloadKeys.REQUEST_STATUS));
        assertEquals("https://cdn/pet.jpg", result.getImageUrl());
        verify(mediaService).resolveUrlMap(org.mockito.ArgumentMatchers.argThat(ids ->
                ids instanceof java.util.Collection<?> c && c.contains(mediaId)));
    }

    @Test
    @DisplayName("REQUEST requestStatus PENDING and REJECTED from DB")
    void requestStatusPendingAndRejected() {
        UUID initiator = UUID.randomUUID();
        UUID pendingId = UUID.randomUUID();
        UUID rejectedId = UUID.randomUUID();
        UUID petId = UUID.randomUUID();

        Notification pending = base(NotificationType.PET_PARTNER_REQUEST, initiator, Map.of(
                NotificationPayloadKeys.REQUEST_ID, pendingId,
                NotificationPayloadKeys.PET_ID, petId));
        Notification rejected = base(NotificationType.PET_PARTNER_REQUEST, initiator, Map.of(
                NotificationPayloadKeys.REQUEST_ID, rejectedId,
                NotificationPayloadKeys.PET_ID, petId));

        when(conversionService.toNotificationDTO(any())).thenAnswer(inv -> toDto(inv.getArgument(0)));
        when(requestRepository.findAllById(anyCollection())).thenReturn(List.of(
                PetPartnerRequest.builder().id(pendingId).status(PartnerRequestStatus.PENDING).build(),
                PetPartnerRequest.builder().id(rejectedId).status(PartnerRequestStatus.REJECTED).build()));
        when(petRepository.findAllById(anyCollection())).thenReturn(List.of(
                Pet.builder().petId(petId).myPicturesMediaIds(List.of()).build()));
        when(mediaService.resolveUrlMap(anyCollection())).thenReturn(Map.of());

        List<NotificationDTO> results = enrichmentService.enrich(recipientId, List.of(pending, rejected));

        assertEquals("PENDING", results.get(0).getPayload().get(NotificationPayloadKeys.REQUEST_STATUS));
        assertEquals("REJECTED", results.get(1).getPayload().get(NotificationPayloadKeys.REQUEST_STATUS));
    }

    @Test
    @DisplayName("REQUEST enriches when payload IDs are UUID objects")
    void requestStatusWithUuidPayloadObjects() {
        UUID initiator = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        UUID petId = UUID.randomUUID();

        Notification n = base(NotificationType.PET_PARTNER_REQUEST, initiator, Map.of(
                NotificationPayloadKeys.REQUEST_ID, requestId,
                NotificationPayloadKeys.PET_ID, petId));
        when(conversionService.toNotificationDTO(n)).thenReturn(toDto(n));
        when(requestRepository.findAllById(anyCollection())).thenReturn(List.of(
                PetPartnerRequest.builder().id(requestId).status(PartnerRequestStatus.PENDING).build()));
        when(petRepository.findAllById(anyCollection())).thenReturn(List.of(
                Pet.builder().petId(petId).myPicturesMediaIds(List.of()).build()));
        when(mediaService.resolveUrlMap(anyCollection())).thenReturn(Map.of());

        NotificationDTO result = enrichmentService.enrich(recipientId, List.of(n)).getFirst();

        assertEquals("PENDING", result.getPayload().get(NotificationPayloadKeys.REQUEST_STATUS));
    }

    @Test
    @DisplayName("MATCH alreadyShared false when no MATCHED activity")
    void matchNotShared() {
        UUID matchId = UUID.randomUUID();
        UUID petId = UUID.randomUUID();
        Map<String, Object> payload = Map.of(
                NotificationPayloadKeys.MATCH_ID, matchId,
                NotificationPayloadKeys.PET_ID, petId);
        Notification n = base(NotificationType.PET_PARTNER_MATCH, UUID.randomUUID(), payload);
        when(conversionService.toNotificationDTO(n)).thenReturn(toDto(n));
        when(activityRepository.findByAuthorIdAndTypeAndMatchIdIn(
                recipientId, ActivityType.MATCHED, Set.of(matchId)))
                .thenReturn(List.of());
        when(petRepository.findAllById(anyCollection())).thenReturn(List.of(
                Pet.builder().petId(petId).myPicturesMediaIds(List.of()).build()));
        when(mediaService.resolveUrlMap(anyCollection())).thenReturn(Map.of());

        NotificationDTO result = enrichmentService.enrich(recipientId, List.of(n)).getFirst();

        assertEquals(false, result.getPayload().get(NotificationPayloadKeys.ALREADY_SHARED));
    }

    @Test
    @DisplayName("MATCH alreadyShared true when MATCHED activity exists")
    void matchAlreadyShared() {
        UUID matchId = UUID.randomUUID();
        UUID petId = UUID.randomUUID();
        Map<String, Object> payload = Map.of(
                NotificationPayloadKeys.MATCH_ID, matchId,
                NotificationPayloadKeys.PET_ID, petId);
        Notification n = base(NotificationType.PET_PARTNER_MATCH, UUID.randomUUID(), payload);
        NotificationDTO dto = toDto(n);
        assertFalse(dto.getPayload().containsKey(NotificationPayloadKeys.ALREADY_SHARED));
        when(conversionService.toNotificationDTO(n)).thenReturn(dto);
        when(activityRepository.findByAuthorIdAndTypeAndMatchIdIn(
                recipientId, ActivityType.MATCHED, Set.of(matchId)))
                .thenReturn(List.of(Activity.builder().matchId(matchId).type(ActivityType.MATCHED).build()));
        when(petRepository.findAllById(anyCollection())).thenReturn(List.of(
                Pet.builder().petId(petId).myPicturesMediaIds(List.of()).build()));
        when(mediaService.resolveUrlMap(anyCollection())).thenReturn(Map.of());

        NotificationDTO result = enrichmentService.enrich(recipientId, List.of(n)).getFirst();

        assertEquals(true, result.getPayload().get(NotificationPayloadKeys.ALREADY_SHARED));
        verify(activityRepository, never()).findByAuthorIdAndTypeAndMatchIdIn(
                eq(recipientId), eq(ActivityType.RELATIONSHIP_ENDED), any());
    }

    @Test
    @DisplayName("ENDED alreadyShared false when no RELATIONSHIP_ENDED activity")
    void endedNotShared() {
        UUID matchId = UUID.randomUUID();
        UUID petId = UUID.randomUUID();
        Map<String, Object> payload = Map.of(
                NotificationPayloadKeys.MATCH_ID, matchId,
                NotificationPayloadKeys.PET_ID, petId);
        Notification n = base(NotificationType.PET_PARTNER_ENDED, UUID.randomUUID(), payload);
        NotificationDTO dto = toDto(n);
        when(conversionService.toNotificationDTO(n)).thenReturn(dto);
        when(activityRepository.findByAuthorIdAndTypeAndMatchIdIn(
                recipientId, ActivityType.RELATIONSHIP_ENDED, Set.of(matchId)))
                .thenReturn(List.of());
        when(petRepository.findAllById(anyCollection())).thenReturn(List.of(
                Pet.builder().petId(petId).build()));
        when(mediaService.resolveUrlMap(anyCollection())).thenReturn(Map.of());

        NotificationDTO result = enrichmentService.enrich(recipientId, List.of(n)).getFirst();

        assertEquals(false, result.getPayload().get(NotificationPayloadKeys.ALREADY_SHARED));
    }

    @Test
    @DisplayName("ENDED alreadyShared true when RELATIONSHIP_ENDED activity exists")
    void endedAlreadyShared() {
        UUID matchId = UUID.randomUUID();
        UUID petId = UUID.randomUUID();
        Map<String, Object> payload = Map.of(
                NotificationPayloadKeys.MATCH_ID, matchId,
                NotificationPayloadKeys.PET_ID, petId);
        Notification n = base(NotificationType.PET_PARTNER_ENDED, UUID.randomUUID(), payload);
        when(conversionService.toNotificationDTO(n)).thenReturn(toDto(n));
        when(activityRepository.findByAuthorIdAndTypeAndMatchIdIn(
                recipientId, ActivityType.RELATIONSHIP_ENDED, Set.of(matchId)))
                .thenReturn(List.of(Activity.builder()
                        .matchId(matchId)
                        .type(ActivityType.RELATIONSHIP_ENDED)
                        .build()));
        when(petRepository.findAllById(anyCollection())).thenReturn(List.of(
                Pet.builder().petId(petId).myPicturesMediaIds(List.of()).build()));
        when(mediaService.resolveUrlMap(anyCollection())).thenReturn(Map.of());

        NotificationDTO result = enrichmentService.enrich(recipientId, List.of(n)).getFirst();

        assertEquals(true, result.getPayload().get(NotificationPayloadKeys.ALREADY_SHARED));
    }

    @Test
    @DisplayName("Partner notification imageUrl null when pet has no pictures")
    void partnerImageNullWhenPetHasNoPictures() {
        UUID requestId = UUID.randomUUID();
        UUID petId = UUID.randomUUID();
        Notification n = base(NotificationType.PET_PARTNER_REQUEST, UUID.randomUUID(), Map.of(
                NotificationPayloadKeys.REQUEST_ID, requestId,
                NotificationPayloadKeys.PET_ID, petId));
        when(conversionService.toNotificationDTO(n)).thenReturn(toDto(n));
        when(requestRepository.findAllById(anyCollection())).thenReturn(List.of(
                PetPartnerRequest.builder().id(requestId).status(PartnerRequestStatus.PENDING).build()));
        when(petRepository.findAllById(anyCollection())).thenReturn(List.of(
                Pet.builder().petId(petId).myPicturesMediaIds(List.of()).build()));
        when(mediaService.resolveUrlMap(anyCollection())).thenReturn(Map.of());

        NotificationDTO result = enrichmentService.enrich(recipientId, List.of(n)).getFirst();

        assertNull(result.getImageUrl());
    }

    @Test
    @DisplayName("REACTION keeps reactionType and uses initiator image")
    void reactionImageAndPayload() {
        UUID initiator = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();
        Map<String, Object> payload = new HashMap<>();
        payload.put(NotificationPayloadKeys.ACTIVITY_ID, activityId);
        payload.put(NotificationPayloadKeys.REACTION_TYPE, "HAHA");
        Notification n = base(NotificationType.ACTIVITY_REACTION, initiator, payload);
        NotificationDTO dto = toDto(n);
        when(conversionService.toNotificationDTO(n)).thenReturn(dto);
        when(userRepository.findAllById(anyCollection())).thenReturn(List.of(
                User.builder().userId(initiator).profilePictureMediaId(mediaId).build()));
        when(mediaService.resolveUrlMap(anyCollection())).thenReturn(Map.of(mediaId, "https://cdn/r.jpg"));

        NotificationDTO result = enrichmentService.enrich(recipientId, List.of(n)).getFirst();

        assertEquals("HAHA", result.getPayload().get(NotificationPayloadKeys.REACTION_TYPE));
        assertEquals(activityId, result.getPayload().get(NotificationPayloadKeys.ACTIVITY_ID));
        assertEquals("https://cdn/r.jpg", result.getImageUrl());
        verify(followRepository, never()).findFollowedIdsAmong(any(), any());
    }

    @Test
    @DisplayName("Mixed page enriches every type in one call with single batch loads")
    void mixedPage() {
        UUID follower = UUID.randomUUID();
        UUID reactor = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        UUID matchId = UUID.randomUUID();
        UUID endedMatchId = UUID.randomUUID();
        UUID petId = UUID.randomUUID();

        Notification follow = base(NotificationType.NEW_FOLLOWER, follower, Map.of());
        Notification reaction = base(NotificationType.ACTIVITY_REACTION, reactor, Map.of(
                NotificationPayloadKeys.ACTIVITY_ID, UUID.randomUUID(),
                NotificationPayloadKeys.REACTION_TYPE, "LIKE"));
        Notification request = base(NotificationType.PET_PARTNER_REQUEST, follower, Map.of(
                NotificationPayloadKeys.REQUEST_ID, requestId,
                NotificationPayloadKeys.PET_ID, petId));
        Notification match = base(NotificationType.PET_PARTNER_MATCH, follower, Map.of(
                NotificationPayloadKeys.MATCH_ID, matchId,
                NotificationPayloadKeys.PET_ID, petId));
        Notification ended = base(NotificationType.PET_PARTNER_ENDED, follower, Map.of(
                NotificationPayloadKeys.MATCH_ID, endedMatchId,
                NotificationPayloadKeys.PET_ID, petId));

        when(conversionService.toNotificationDTO(any())).thenAnswer(inv -> toDto(inv.getArgument(0)));
        when(followRepository.findFollowedIdsAmong(eq(recipientId), anyCollection())).thenReturn(Set.of());
        when(requestRepository.findAllById(anyCollection())).thenReturn(List.of(
                PetPartnerRequest.builder().id(requestId).status(PartnerRequestStatus.PENDING).build()));
        when(activityRepository.findByAuthorIdAndTypeAndMatchIdIn(
                recipientId, ActivityType.MATCHED, Set.of(matchId))).thenReturn(List.of());
        when(activityRepository.findByAuthorIdAndTypeAndMatchIdIn(
                recipientId, ActivityType.RELATIONSHIP_ENDED, Set.of(endedMatchId))).thenReturn(List.of());
        when(userRepository.findAllById(anyCollection())).thenReturn(List.of(
                User.builder().userId(follower).build(),
                User.builder().userId(reactor).build()));
        when(petRepository.findAllById(anyCollection())).thenReturn(List.of(
                Pet.builder().petId(petId).myPicturesMediaIds(List.of()).build()));
        when(mediaService.resolveUrlMap(anyCollection())).thenReturn(Map.of());

        List<NotificationDTO> results = enrichmentService.enrich(
                recipientId, List.of(follow, reaction, request, match, ended));

        assertEquals(5, results.size());
        assertEquals(false, results.get(0).getPayload().get(NotificationPayloadKeys.ALREADY_FOLLOWING));
        assertEquals("LIKE", results.get(1).getPayload().get(NotificationPayloadKeys.REACTION_TYPE));
        assertEquals("PENDING", results.get(2).getPayload().get(NotificationPayloadKeys.REQUEST_STATUS));
        assertEquals(false, results.get(3).getPayload().get(NotificationPayloadKeys.ALREADY_SHARED));
        assertEquals(false, results.get(4).getPayload().get(NotificationPayloadKeys.ALREADY_SHARED));

        verify(requestRepository, times(1)).findAllById(anyCollection());
        verify(petRepository, times(1)).findAllById(anyCollection());
        verify(userRepository, times(1)).findAllById(anyCollection());
        verify(followRepository, times(1)).findFollowedIdsAmong(eq(recipientId), anyCollection());
    }

    private Notification base(NotificationType type, UUID initiatorId, Map<String, Object> payload) {
        return Notification.builder()
                .notificationId(UUID.randomUUID())
                .recipientId(recipientId)
                .initiatorId(initiatorId)
                .type(type)
                .message("msg")
                .status(NotificationStatus.UNREAD)
                .createdAt(Instant.now())
                .payload(new HashMap<>(payload))
                .build();
    }

    private NotificationDTO toDto(Notification n) {
        return NotificationDTO.builder()
                .notificationId(n.getNotificationId())
                .recipientId(n.getRecipientId())
                .initiatorId(n.getInitiatorId())
                .type(n.getType())
                .message(n.getMessage())
                .status(n.getStatus())
                .createdAt(n.getCreatedAt())
                .payload(new HashMap<>(n.getPayload() == null ? Map.of() : n.getPayload()))
                .build();
    }
}
