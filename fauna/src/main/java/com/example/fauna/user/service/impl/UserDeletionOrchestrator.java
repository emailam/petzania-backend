package com.example.fauna.user.service.impl;

import com.example.fauna._common.service.contract.IPresenceService;
import com.example.fauna.social.repository.BlockRepository;
import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.social.repository.FollowRepository;
import com.example.fauna.chat.repository.MessageReactionRepository;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.chat.repository.UserChatRepository;
import com.example.fauna.notification.repository.NotificationRepository;
import com.example.fauna.cloud.repository.MediaRepository;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.partner.repository.PetPartnerRequestRepository;
import com.example.fauna.notification.service.impl.NotificationUnreadCounterService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Soft deletes everything that belongs to a user when their account is deactivated.
 * Mirrors the old hard-delete cascade, but flips deleted_at instead of removing rows.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class UserDeletionOrchestrator {

    private final PetRepository petRepository;
    private final PetMatchRepository petMatchRepository;
    private final PetPartnerRequestRepository petPartnerRequestRepository;
    private final MediaRepository mediaRepository;
    private final ChatRepository chatRepository;
    private final UserChatRepository userChatRepository;
    private final MessageRepository messageRepository;
    private final MessageReactionRepository messageReactionRepository;
    private final FollowRepository followRepository;
    private final BlockRepository blockRepository;
    private final NotificationRepository notificationRepository;

    private final IPresenceService presenceService;
    private final NotificationUnreadCounterService notificationUnreadCounterService;
    private final UserCoreCacheService userCoreCacheService;

    public void softDeleteUserData(UUID userId) {
        Instant now = Instant.now();

        // Chat-scoped data must be soft deleted before the chats themselves, because the
        // subqueries below only see chats that are still active.
        messageReactionRepository.softDeleteByChatParticipant(userId, now);
        messageRepository.softDeleteByChatParticipant(userId, now);
        userChatRepository.softDeleteByChatParticipant(userId, now);
        chatRepository.softDeleteByParticipant(userId, now);

        // Partner matches/requests must be cleaned before the pets are soft-deleted, otherwise the
        // surviving partner stays stuck "already matched". Capture pet ids while still visible.
        List<UUID> petIds = petRepository.findByUserId(userId).stream().map(Pet::getPetId).toList();
        if (!petIds.isEmpty()) {
            petMatchRepository.endActiveMatchesForPets(petIds, now);
            petPartnerRequestRepository.cancelPendingForPets(petIds);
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
        notificationUnreadCounterService.reset(userId);
        userCoreCacheService.evict(userId);

        log.info("user soft-deleted");
    }
}