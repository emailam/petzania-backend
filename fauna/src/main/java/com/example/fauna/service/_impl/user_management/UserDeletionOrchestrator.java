package com.example.fauna.service._impl.user_management;

import com.example.fauna.repository.adoption_and_breeding.PetPostReactionRepository;
import com.example.fauna.repository.adoption_and_breeding.PetPostRepository;
import com.example.fauna.repository.friends_and_chats.BlockRepository;
import com.example.fauna.repository.friends_and_chats.ChatRepository;
import com.example.fauna.repository.friends_and_chats.FollowRepository;
import com.example.fauna.repository.friends_and_chats.MessageReactionRepository;
import com.example.fauna.repository.friends_and_chats.MessageRepository;
import com.example.fauna.repository.friends_and_chats.UserChatRepository;
import com.example.fauna.repository.notification.NotificationRepository;
import com.example.fauna.repository.user_management.MediaRepository;
import com.example.fauna.repository.user_management.PetRepository;
import com.example.fauna.service._impl.notification.NotificationUnreadCounterService;
import com.example.fauna.service.user_management.IPresenceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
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
    private final MediaRepository mediaRepository;
    private final PetPostRepository petPostRepository;
    private final PetPostReactionRepository petPostReactionRepository;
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

        // Pets and pet posts.
        petPostRepository.softDeleteByOwner(userId, now);
        petPostReactionRepository.softDeleteByUser(userId, now);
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

        log.info("Soft deleted all data for user {}", userId);
    }
}
