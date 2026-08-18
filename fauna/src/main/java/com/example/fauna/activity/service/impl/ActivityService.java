package com.example.fauna.activity.service.impl;

import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna.activity.model.dto.ActivityDTO;
import com.example.fauna.activity.model.dto.ActivityReactorDTO;
import com.example.fauna.activity.model.dto.ShareActivityDTO;
import com.example.fauna.activity.model.entity.Activity;
import com.example.fauna.activity.model.entity.ActivityReaction;
import com.example.fauna.activity.model.enums.ActivityReactionType;
import com.example.fauna.activity.model.enums.ActivityType;
import com.example.fauna.activity.model.exception.ActivityNotAllowed;
import com.example.fauna.activity.model.exception.ActivityNotFound;
import com.example.fauna.activity.repository.ActivityReactionRepository;
import com.example.fauna.activity.repository.ActivityRepository;
import com.example.fauna.activity.service.contract.IActivityConversionService;
import com.example.fauna.activity.service.contract.IActivityService;
import com.example.fauna.notification.service.impl.NotificationPublisher;
import com.example.fauna.partner.model.entity.PetMatch;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.pet.model.dto.PetDTO;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.exception.PetNotFound;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.pet.service.contract.IPetConversionService;
import com.example.fauna.social.repository.FollowRepository;
import com.example.fauna.social.util.BlockGuard;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.user.repository.UserRepository;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@AllArgsConstructor
@Transactional
public class ActivityService implements IActivityService {

    private final ActivityRepository activityRepository;
    private final ActivityReactionRepository reactionRepository;
    private final PetMatchRepository matchRepository;
    private final PetRepository petRepository;
    private final UserRepository userRepository;
    private final FollowRepository followRepository;
    private final BlockGuard blockGuard;
    private final NotificationPublisher notificationPublisher;
    private final IPetConversionService petConversionService;
    private final IActivityConversionService conversionService;

    @Override
    public ActivityDTO share(UUID authorId, ShareActivityDTO dto) {
        return switch (dto.getType()) {
            case MATCHED, RELATIONSHIP_ENDED -> shareMatchEvent(authorId, dto.getType(), dto.getMatchId());
            case NEW_PET -> shareNewPet(authorId, dto.getSubjectPetId());
        };
    }

    @Override
    public void delete(UUID authorId, UUID activityId) {
        Activity activity = activityRepository.findById(activityId)
                .orElseThrow(() -> new ActivityNotFound("Activity not found"));
        if (!activity.getAuthorId().equals(authorId)) {
            throw new UserAccessDenied("Only the author can delete this activity");
        }
        reactionRepository.softDeleteByActivityId(activityId, Instant.now());
        activityRepository.delete(activity);
    }

    @Override
    public Page<ActivityDTO> getFeed(UUID viewerId, int page, int size) {
        List<UUID> following = followRepository.findFollowedIdsByFollowerId(viewerId);
        if (following.isEmpty()) {
            return Page.empty(PageRequest.of(page, size));
        }
        Page<Activity> activities = activityRepository.findFeedForViewer(
                following, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return activities.map(a -> toDto(a, viewerId));
    }

    @Override
    public Page<ActivityDTO> getMyActivities(UUID userId, int page, int size) {
        Page<Activity> activities = activityRepository.findByAuthorId(
                userId,
                PageRequest.of(page, size, Sort.by(
                        Sort.Order.desc("createdAt"),
                        Sort.Order.desc("id"))));
        return activities.map(activity -> toDto(activity, userId));
    }

    @Override
    public ActivityDTO react(UUID userId, UUID activityId, ActivityReactionType reactionType) {
        Activity activity = activityRepository.findById(activityId)
                .orElseThrow(() -> new ActivityNotFound("Activity not found"));
        blockGuard.assertNotBlocked(userId, activity.getAuthorId());

        Optional<ActivityReaction> existing = reactionRepository.findByActivityIdAndUserId(activityId, userId);
        if (existing.isPresent()) {
            existing.get().setReactionType(reactionType);
            reactionRepository.save(existing.get());
        } else if (reactionRepository.existsIncludingDeleted(activityId, userId)) {
            reactionRepository.restore(activityId, userId, reactionType.name());
        } else {
            reactionRepository.save(ActivityReaction.builder()
                    .activityId(activityId)
                    .userId(userId)
                    .reactionType(reactionType)
                    .build());
        }

        if (!userId.equals(activity.getAuthorId())) {
            String username = userRepository.findById(userId)
                    .map(User::getUsername)
                    .orElse("Someone");
            notificationPublisher.sendActivityReactionNotification(
                    activity.getAuthorId(), userId, activityId, username, reactionType);
        }
        return toDto(activity, userId);
    }

    @Override
    public void removeReaction(UUID userId, UUID activityId) {
        Activity activity = activityRepository.findById(activityId)
                .orElseThrow(() -> new ActivityNotFound("Activity not found"));
        blockGuard.assertNotBlocked(userId, activity.getAuthorId());
        ActivityReaction reaction = reactionRepository.findByActivityIdAndUserId(activityId, userId)
                .orElseThrow(() -> new ActivityNotFound("Reaction not found"));
        reactionRepository.delete(reaction);
    }

    @Override
    public Page<ActivityReactorDTO> getReactors(UUID viewerId, UUID activityId, int page, int size) {
        Activity activity = activityRepository.findById(activityId)
                .orElseThrow(() -> new ActivityNotFound("Activity not found"));
        blockGuard.assertNotBlocked(viewerId, activity.getAuthorId());

        Page<ActivityReaction> reactors = reactionRepository.findReactorsForViewer(
                activityId, viewerId, PageRequest.of(page, size));
        List<UUID> userIds = reactors.map(ActivityReaction::getUserId).getContent();
        Map<UUID, User> users = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getUserId, Function.identity()));
        Set<UUID> followed = userIds.isEmpty()
                ? Set.of()
                : followRepository.findFollowedIdsAmong(viewerId, userIds);

        return reactors.map(r -> conversionService.mapReactor(
                r, users.get(r.getUserId()), followed.contains(r.getUserId())));
    }

    private ActivityDTO shareMatchEvent(UUID authorId, ActivityType type, UUID matchId) {
        if (matchId == null) {
            throw new ActivityNotAllowed("matchId is required for " + type);
        }
        Optional<Activity> existing = activityRepository.findByAuthorIdAndTypeAndMatchId(authorId, type, matchId);
        if (existing.isPresent()) {
            return toDto(existing.get(), authorId);
        }

        PetMatch match = matchRepository.findById(matchId)
                .orElseThrow(() -> new ActivityNotAllowed("Match not found"));
        if (type == ActivityType.MATCHED && !match.isActive()) {
            throw new ActivityNotAllowed("Can only share MATCHED for an active relationship");
        }
        if (type == ActivityType.RELATIONSHIP_ENDED && match.isActive()) {
            throw new ActivityNotAllowed("Can only share RELATIONSHIP_ENDED after the relationship ended");
        }

        Pet petA = requirePet(match.getPetAId());
        Pet petB = requirePet(match.getPetBId());
        if (!petA.getUserId().equals(authorId) && !petB.getUserId().equals(authorId)) {
            throw new UserAccessDenied("You can only share your own match events");
        }

        Pet subject = petA.getUserId().equals(authorId) ? petA : petB;
        Pet partner = petA.getUserId().equals(authorId) ? petB : petA;

        Activity activity = activityRepository.save(Activity.builder()
                .authorId(authorId)
                .type(type)
                .matchId(matchId)
                .subjectPetId(subject.getPetId())
                .partnerPetId(partner.getPetId())
                .partnerOwnerId(partner.getUserId())
                .build());
        return toDto(activity, authorId);
    }

    private ActivityDTO shareNewPet(UUID authorId, UUID subjectPetId) {
        if (subjectPetId == null) {
            throw new ActivityNotAllowed("subjectPetId is required for NEW_PET");
        }
        Optional<Activity> existing = activityRepository.findByAuthorIdAndTypeAndSubjectPetId(
                authorId, ActivityType.NEW_PET, subjectPetId);
        if (existing.isPresent()) {
            return toDto(existing.get(), authorId);
        }

        Pet subject = requirePet(subjectPetId);
        if (!subject.getUserId().equals(authorId)) {
            throw new UserAccessDenied("You can only share your own pets");
        }

        Activity activity = activityRepository.save(Activity.builder()
                .authorId(authorId)
                .type(ActivityType.NEW_PET)
                .subjectPetId(subjectPetId)
                .build());
        return toDto(activity, authorId);
    }

    private ActivityDTO toDto(Activity activity, UUID viewerId) {
        User author = userRepository.findById(activity.getAuthorId())
                .orElseThrow(() -> new UserNotFound("Author not found"));
        PetDTO subjectPet = activity.getSubjectPetId() == null ? null
                : petRepository.findById(activity.getSubjectPetId())
                .map(petConversionService::mapToPetDTO)
                .orElse(null);
        PetDTO partnerPet = activity.getPartnerPetId() == null ? null
                : petRepository.findById(activity.getPartnerPetId())
                .map(petConversionService::mapToPetDTO)
                .orElse(null);
        User partnerOwner = activity.getPartnerOwnerId() == null ? null
                : userRepository.findById(activity.getPartnerOwnerId()).orElse(null);

        Map<ActivityReactionType, Long> counts = reactionCounts(activity.getId());
        ActivityReactionType viewerReaction = reactionRepository
                .findByActivityIdAndUserId(activity.getId(), viewerId)
                .map(ActivityReaction::getReactionType)
                .orElse(null);

        return conversionService.mapToActivityDTO(
                activity, author, subjectPet, partnerPet, partnerOwner, counts, viewerReaction);
    }

    private Map<ActivityReactionType, Long> reactionCounts(UUID activityId) {
        Map<ActivityReactionType, Long> counts = new EnumMap<>(ActivityReactionType.class);
        for (ActivityReactionType type : ActivityReactionType.values()) {
            counts.put(type, 0L);
        }
        for (Object[] row : reactionRepository.countByActivityIdGrouped(activityId)) {
            counts.put((ActivityReactionType) row[0], (Long) row[1]);
        }
        return counts;
    }

    private Pet requirePet(UUID petId) {
        return petRepository.findById(petId)
                .orElseThrow(() -> new PetNotFound("Pet not found with ID: " + petId));
    }
}
