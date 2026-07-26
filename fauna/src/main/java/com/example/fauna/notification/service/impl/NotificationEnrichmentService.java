package com.example.fauna.notification.service.impl;

import com.example.fauna.activity.model.entity.Activity;
import com.example.fauna.activity.model.enums.ActivityType;
import com.example.fauna.activity.repository.ActivityRepository;
import com.example.fauna.cloud.service.impl.MediaService;
import com.example.fauna.notification.model.NotificationPayloadKeys;
import com.example.fauna.notification.model.dto.NotificationDTO;
import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.model.enums.NotificationType;
import com.example.fauna.notification.service.contract.INotificationConversionService;
import com.example.fauna.notification.util.NotificationPayloadUtil;
import com.example.fauna.partner.model.entity.PetPartnerRequest;
import com.example.fauna.partner.repository.PetPartnerRequestRepository;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.social.repository.FollowRepository;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class NotificationEnrichmentService {

    private final INotificationConversionService conversionService;
    private final FollowRepository followRepository;
    private final PetPartnerRequestRepository requestRepository;
    private final ActivityRepository activityRepository;
    private final UserRepository userRepository;
    private final PetRepository petRepository;
    private final MediaService mediaService;

    public List<NotificationDTO> enrich(UUID recipientId, List<Notification> notifications) {
        if (notifications == null || notifications.isEmpty()) {
            return List.of();
        }

        List<NotificationDTO> dtos = notifications.stream()
                .map(conversionService::toNotificationDTO)
                .toList();

        Set<UUID> followInitiatorIds = new HashSet<>();
        Set<UUID> requestIds = new HashSet<>();
        Set<UUID> matchedMatchIds = new HashSet<>();
        Set<UUID> endedMatchIds = new HashSet<>();
        Set<UUID> userImageInitiatorIds = new HashSet<>();
        Set<UUID> petImageIds = new HashSet<>();

        for (NotificationDTO dto : dtos) {
            Map<String, Object> payload = dto.getPayload() == null ? new HashMap<>() : dto.getPayload();
            dto.setPayload(payload);
            switch (dto.getType()) {
                case NEW_FOLLOWER -> {
                    followInitiatorIds.add(dto.getInitiatorId());
                    userImageInitiatorIds.add(dto.getInitiatorId());
                }
                case ACTIVITY_REACTION -> userImageInitiatorIds.add(dto.getInitiatorId());
                case PET_PARTNER_REQUEST -> {
                    UUID requestId = NotificationPayloadUtil.readUuid(payload, NotificationPayloadKeys.REQUEST_ID);
                    if (requestId != null) {
                        requestIds.add(requestId);
                    }
                    UUID petId = NotificationPayloadUtil.readUuid(payload, NotificationPayloadKeys.PET_ID);
                    if (petId != null) {
                        petImageIds.add(petId);
                    }
                }
                case PET_PARTNER_MATCH -> {
                    UUID matchId = NotificationPayloadUtil.readUuid(payload, NotificationPayloadKeys.MATCH_ID);
                    if (matchId != null) {
                        matchedMatchIds.add(matchId);
                    }
                    UUID petId = NotificationPayloadUtil.readUuid(payload, NotificationPayloadKeys.PET_ID);
                    if (petId != null) {
                        petImageIds.add(petId);
                    }
                }
                case PET_PARTNER_ENDED -> {
                    UUID matchId = NotificationPayloadUtil.readUuid(payload, NotificationPayloadKeys.MATCH_ID);
                    if (matchId != null) {
                        endedMatchIds.add(matchId);
                    }
                    UUID petId = NotificationPayloadUtil.readUuid(payload, NotificationPayloadKeys.PET_ID);
                    if (petId != null) {
                        petImageIds.add(petId);
                    }
                }
                default -> {
                }
            }
        }

        Set<UUID> alreadyFollowing = followInitiatorIds.isEmpty()
                ? Set.of()
                : followRepository.findFollowedIdsAmong(recipientId, followInitiatorIds);

        Map<UUID, PetPartnerRequest> requestsById = requestIds.isEmpty()
                ? Map.of()
                : requestRepository.findAllById(requestIds).stream()
                .collect(Collectors.toMap(PetPartnerRequest::getId, Function.identity()));

        Set<UUID> sharedMatched = loadSharedMatchIds(recipientId, ActivityType.MATCHED, matchedMatchIds);
        Set<UUID> sharedEnded = loadSharedMatchIds(recipientId, ActivityType.RELATIONSHIP_ENDED, endedMatchIds);

        Map<UUID, User> usersById = userImageInitiatorIds.isEmpty()
                ? Map.of()
                : userRepository.findAllById(userImageInitiatorIds).stream()
                .collect(Collectors.toMap(User::getUserId, Function.identity()));

        Map<UUID, Pet> petsById = petImageIds.isEmpty()
                ? Map.of()
                : petRepository.findAllById(petImageIds).stream()
                .collect(Collectors.toMap(Pet::getPetId, Function.identity()));

        List<UUID> mediaIds = new ArrayList<>();
        Map<UUID, UUID> initiatorToMedia = new HashMap<>();
        Map<UUID, UUID> petToMedia = new HashMap<>();

        for (UUID initiatorId : userImageInitiatorIds) {
            User user = usersById.get(initiatorId);
            if (user != null && user.getProfilePictureMediaId() != null) {
                initiatorToMedia.put(initiatorId, user.getProfilePictureMediaId());
                mediaIds.add(user.getProfilePictureMediaId());
            }
        }
        for (UUID petId : petImageIds) {
            Pet pet = petsById.get(petId);
            if (pet != null && pet.getMyPicturesMediaIds() != null && !pet.getMyPicturesMediaIds().isEmpty()) {
                UUID mediaId = pet.getMyPicturesMediaIds().getFirst();
                petToMedia.put(petId, mediaId);
                mediaIds.add(mediaId);
            }
        }

        Map<UUID, String> mediaUrlById = mediaService.resolveUrlMap(mediaIds);

        for (NotificationDTO dto : dtos) {
            Map<String, Object> payload = dto.getPayload();
            switch (dto.getType()) {
                case NEW_FOLLOWER -> payload.put(
                        NotificationPayloadKeys.ALREADY_FOLLOWING,
                        alreadyFollowing.contains(dto.getInitiatorId()));
                case PET_PARTNER_REQUEST -> {
                    UUID requestId = NotificationPayloadUtil.readUuid(payload, NotificationPayloadKeys.REQUEST_ID);
                    PetPartnerRequest request = requestId == null ? null : requestsById.get(requestId);
                    if (request != null) {
                        payload.put(NotificationPayloadKeys.REQUEST_STATUS, request.getStatus().name());
                    } else {
                        payload.remove(NotificationPayloadKeys.REQUEST_STATUS);
                    }
                }
                case PET_PARTNER_MATCH -> {
                    UUID matchId = NotificationPayloadUtil.readUuid(payload, NotificationPayloadKeys.MATCH_ID);
                    payload.put(NotificationPayloadKeys.ALREADY_SHARED,
                            matchId != null && sharedMatched.contains(matchId));
                }
                case PET_PARTNER_ENDED -> {
                    UUID matchId = NotificationPayloadUtil.readUuid(payload, NotificationPayloadKeys.MATCH_ID);
                    payload.put(NotificationPayloadKeys.ALREADY_SHARED,
                            matchId != null && sharedEnded.contains(matchId));
                }
                default -> {
                }
            }

            if (dto.getType() == NotificationType.NEW_FOLLOWER
                    || dto.getType() == NotificationType.ACTIVITY_REACTION) {
                UUID mediaId = initiatorToMedia.get(dto.getInitiatorId());
                dto.setImageUrl(mediaId == null ? null : mediaUrlById.get(mediaId));
            } else if (EnumSet.of(
                    NotificationType.PET_PARTNER_REQUEST,
                    NotificationType.PET_PARTNER_MATCH,
                    NotificationType.PET_PARTNER_ENDED).contains(dto.getType())) {
                UUID petId = NotificationPayloadUtil.readUuid(payload, NotificationPayloadKeys.PET_ID);
                UUID mediaId = petId == null ? null : petToMedia.get(petId);
                dto.setImageUrl(mediaId == null ? null : mediaUrlById.get(mediaId));
            }
        }

        return dtos;
    }

    private Set<UUID> loadSharedMatchIds(UUID recipientId, ActivityType type, Set<UUID> matchIds) {
        if (matchIds.isEmpty()) {
            return Set.of();
        }
        return activityRepository.findByAuthorIdAndTypeAndMatchIdIn(recipientId, type, matchIds).stream()
                .map(Activity::getMatchId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }
}
