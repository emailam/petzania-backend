package com.example.fauna.user.service.impl;

import com.example.fauna._common.service.contract.IPresenceService;
import com.example.fauna.activity.repository.ActivityReactionRepository;
import com.example.fauna.activity.repository.ActivityRepository;
import com.example.fauna.social.repository.BlockRepository;
import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.social.repository.FollowRepository;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.notification.repository.NotificationRepository;
import com.example.fauna.cloud.repository.MediaRepository;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.partner.repository.PetPartnerRequestRepository;
import com.example.fauna.partner.service.impl.PartnerFeedCache;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static com.example.fauna._common.constant.CommonConstants.PETS_CACHE_NAME;

/**
 * Soft deletes everything that belongs to a user when their account is deactivated.
 * Mirrors the old hard-delete cascade, but flips deleted_at instead of removing rows.
 */
@Service
@Transactional
@RequiredArgsConstructor
@Slf4j
public class UserDeletionOrchestrator {

    private static final Duration HARD_DELETE_RETENTION = Duration.ofDays(30);
    private static final int HARD_DELETE_BATCH_SIZE = 100;

    private final PetRepository petRepository;
    private final PetMatchRepository petMatchRepository;
    private final PetPartnerRequestRepository petPartnerRequestRepository;
    private final MediaRepository mediaRepository;
    private final ChatRepository chatRepository;
    private final MessageRepository messageRepository;
    private final FollowRepository followRepository;
    private final BlockRepository blockRepository;
    private final NotificationRepository notificationRepository;
    private final ActivityRepository activityRepository;
    private final ActivityReactionRepository activityReactionRepository;
    private final UserHardPurgeService hardPurgeService;

    private final IPresenceService presenceService;
    private final UserCoreCacheService userCoreCacheService;
    private final PartnerFeedCache partnerFeedCache;
    private final CacheManager cacheManager;

    public void softDeleteUserData(UUID userId) {
        Instant now = Instant.now();

        // Chat-scoped data must be soft deleted before the chats themselves, because the
        // subqueries below only see chats that are still active.
        messageRepository.softDeleteByChatParticipant(userId, now);
        chatRepository.softDeleteByParticipant(userId, now);

        // Partner matches/requests must be cleaned before the pets are soft-deleted, otherwise the
        // surviving partner stays stuck "already matched". Capture pet ids while still visible.
        List<UUID> petIds = petRepository.findByUserId(userId).stream().map(Pet::getPetId).toList();
        if (!petIds.isEmpty()) {
            petMatchRepository.endActiveMatchesForPets(petIds, now);
            petPartnerRequestRepository.cancelPendingForPets(petIds);
        }

        // Activities + reactions (reactions on authored activities, then reactor's own).
        activityReactionRepository.softDeleteOnActivitiesByAuthor(userId, now);
        activityReactionRepository.softDeleteByUser(userId, now);
        activityRepository.softDeleteByAuthor(userId, now);

        // Another owner's match activity can still reference one of this user's pets.
        // Mirror normal pet deletion so those activities and their reactions do not stay visible
        // with a missing subject/partner pet. Pet-based notifications are cleaned as well.
        for (UUID petId : petIds) {
            activityReactionRepository.softDeleteOnActivitiesReferencingPet(petId, now);
            activityRepository.softDeleteByReferencedPet(petId, now);
            notificationRepository.softDeleteByPetId(petId, now);
        }

        // Pets and media.
        petRepository.softDeleteByUser(userId, now);
        mediaRepository.softDeleteByUser(userId, now);

        // Social graph.
        followRepository.softDeleteByUser(userId, now);
        blockRepository.softDeleteByUser(userId, now);

        // Notifications received or triggered by the user.
        notificationRepository.softDeleteByUser(userId, now);

        // Redis / cache cleanup.
        presenceService.clear(userId);
        userCoreCacheService.evict(userId);
        Cache petsCache = cacheManager.getCache(PETS_CACHE_NAME);
        for (UUID petId : petIds) {
            if (petsCache != null) {
                petsCache.evict(petId);
            }
        }
        if (!petIds.isEmpty()) {
            partnerFeedCache.evictAll();
        }

        log.info("user soft-deleted");
    }

    @Scheduled(cron = "0 0 3 * * *", zone = "UTC")
    public void hardDeleteExpiredUsers() {
        Instant cutoff = Instant.now().minus(HARD_DELETE_RETENTION);
        UUID cursor = null;
        int purged = 0;
        int failed = 0;

        while (true) {
            List<UUID> candidates = hardPurgeService.findEligibleUserIds(
                    cutoff, cursor, HARD_DELETE_BATCH_SIZE);
            if (candidates.isEmpty()) {
                break;
            }

            for (UUID userId : candidates) {
                try {
                    if (hardPurgeService.purgeOne(userId, cutoff)) {
                        purged++;
                    }
                } catch (RuntimeException exception) {
                    failed++;
                    log.error("Failed to hard-purge an account; it will be retried", exception);
                }
            }

            cursor = candidates.getLast();
            if (candidates.size() < HARD_DELETE_BATCH_SIZE) {
                break;
            }
        }

        log.info("Account hard-purge finished: purged={}, failed={}", purged, failed);
    }
}
