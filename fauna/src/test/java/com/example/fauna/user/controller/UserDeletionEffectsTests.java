package com.example.fauna.user.controller;

import com.example.fauna.activity.model.entity.Activity;
import com.example.fauna.activity.model.entity.ActivityReaction;
import com.example.fauna.activity.model.enums.ActivityReactionType;
import com.example.fauna.activity.model.enums.ActivityType;
import com.example.fauna.activity.repository.ActivityReactionRepository;
import com.example.fauna.activity.repository.ActivityRepository;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.enums.MessageReact;
import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.cloud.model.entity.Media;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.cloud.repository.MediaRepository;
import com.example.fauna.notification.model.NotificationPayloadKeys;
import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.model.enums.NotificationStatus;
import com.example.fauna.notification.model.enums.NotificationType;
import com.example.fauna.notification.repository.NotificationRepository;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.social.model.entity.Block;
import com.example.fauna.social.model.entity.Follow;
import com.example.fauna.social.repository.BlockRepository;
import com.example.fauna.social.repository.FollowRepository;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.repository.UserRepository;
import com.example.fauna.user.service.impl.UserDeletionOrchestrator;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies the soft-delete cascade in {@link UserDeletionOrchestrator} against the current
 * id-based entity model. Deactivating a user flips {@code deleted_at} on everything that
 * belongs to them (and on the chats they participate in) while leaving unrelated data intact.
 */
@Transactional
public class UserDeletionEffectsTests extends IntegrationTestBase {

    @Autowired private UserRepository userRepository;
    @Autowired private FollowRepository followRepository;
    @Autowired private BlockRepository blockRepository;
    @Autowired private ChatRepository chatRepository;
    @Autowired private MessageRepository messageRepository;
    @Autowired private MediaRepository mediaRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private PetRepository petRepository;
    @Autowired private ActivityRepository activityRepository;
    @Autowired private ActivityReactionRepository activityReactionRepository;
    @Autowired private UserDeletionOrchestrator userDeletionOrchestrator;

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * Deactivates a user the same way UserService does: soft delete the user row, then
     * cascade soft delete everything that belongs to them.
     */
    private void deactivateUser(UUID userId) {
        userRepository.deleteById(userId);
        userDeletionOrchestrator.softDeleteUserData(userId);
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void testUserDeletion_ShouldCascadeDeleteAllFollowRelationships() {
        String timestamp = String.valueOf(System.currentTimeMillis());
        User userToDelete = createUser("deleteUser_" + timestamp);
        User followedByUser = createUser("followedByUser_" + timestamp);
        User followerOfUser = createUser("followerOfUser_" + timestamp);
        User unrelatedUser1 = createUser("unrelated1_" + timestamp);
        User unrelatedUser2 = createUser("unrelated2_" + timestamp);

        Follow userFollows = createFollow(userToDelete, followedByUser);
        Follow someoneFollowsUser = createFollow(followerOfUser, userToDelete);

        Follow unrelatedFollow = createFollow(unrelatedUser1, unrelatedUser2);
        Follow unrelatedFollow2 = createFollow(unrelatedUser1, followerOfUser);
        Follow unrelatedFollow3 = createFollow(unrelatedUser1, followedByUser);
        Follow unrelatedFollow4 = createFollow(unrelatedUser2, followerOfUser);
        Follow unrelatedFollow5 = createFollow(unrelatedUser2, followedByUser);

        deactivateUser(userToDelete.getUserId());

        assertFalse(userRepository.existsById(userToDelete.getUserId()));
        assertFalse(followRepository.existsById(userFollows.getId()));
        assertFalse(followRepository.existsById(someoneFollowsUser.getId()));

        assertTrue(followRepository.existsById(unrelatedFollow.getId()));
        assertTrue(followRepository.existsById(unrelatedFollow2.getId()));
        assertTrue(followRepository.existsById(unrelatedFollow3.getId()));
        assertTrue(followRepository.existsById(unrelatedFollow4.getId()));
        assertTrue(followRepository.existsById(unrelatedFollow5.getId()));
        assertTrue(userRepository.existsById(followedByUser.getUserId()));
        assertTrue(userRepository.existsById(followerOfUser.getUserId()));
        assertTrue(userRepository.existsById(unrelatedUser1.getUserId()));
        assertTrue(userRepository.existsById(unrelatedUser2.getUserId()));
    }

    @Test
    void testUserDeletion_ShouldCascadeDeleteAllBlockRelationships() {
        String timestamp = String.valueOf(System.currentTimeMillis());
        User userToDelete = createUser("deleteUser_" + timestamp);
        User blockedByUser = createUser("blockedByUser_" + timestamp);
        User blockerOfUser = createUser("blockerOfUser_" + timestamp);
        User unrelatedUser1 = createUser("unrelated1_" + timestamp);
        User unrelatedUser2 = createUser("unrelated2_" + timestamp);

        Block userBlocks = createBlock(userToDelete, blockedByUser);
        Block someoneBlocksUser = createBlock(blockerOfUser, userToDelete);

        Block unrelatedBlock = createBlock(unrelatedUser1, unrelatedUser2);
        Block unrelatedBlock2 = createBlock(unrelatedUser1, blockerOfUser);
        Block unrelatedBlock3 = createBlock(unrelatedUser1, blockedByUser);
        Block unrelatedBlock4 = createBlock(unrelatedUser2, blockerOfUser);
        Block unrelatedBlock5 = createBlock(unrelatedUser2, blockedByUser);

        deactivateUser(userToDelete.getUserId());

        assertFalse(userRepository.existsById(userToDelete.getUserId()));
        assertFalse(blockRepository.existsById(userBlocks.getBlockId()));
        assertFalse(blockRepository.existsById(someoneBlocksUser.getBlockId()));

        assertTrue(blockRepository.existsById(unrelatedBlock.getBlockId()));
        assertTrue(blockRepository.existsById(unrelatedBlock2.getBlockId()));
        assertTrue(blockRepository.existsById(unrelatedBlock3.getBlockId()));
        assertTrue(blockRepository.existsById(unrelatedBlock4.getBlockId()));
        assertTrue(blockRepository.existsById(unrelatedBlock5.getBlockId()));
        assertTrue(userRepository.existsById(unrelatedUser1.getUserId()));
        assertTrue(userRepository.existsById(unrelatedUser2.getUserId()));
        assertTrue(userRepository.existsById(blockedByUser.getUserId()));
        assertTrue(userRepository.existsById(blockerOfUser.getUserId()));
    }

    @Test
    void testUserDeletion_ShouldHandleChatDeletionCorrectly() {
        String timestamp = String.valueOf(System.currentTimeMillis());
        User userToDelete = createUser("deleteUser_" + timestamp);
        User chatPartner1 = createUser("partner1_" + timestamp);
        User chatPartner2 = createUser("partner2_" + timestamp);
        User unrelatedUser1 = createUser("unrelated1_" + timestamp);
        User unrelatedUser2 = createUser("unrelated2_" + timestamp);

        Chat chat1 = createChat(userToDelete, chatPartner1);
        Chat chat2 = createChat(userToDelete, chatPartner2);
        Chat unrelatedChat = createChat(unrelatedUser1, unrelatedUser2);
        Chat unrelatedChat2 = createChat(unrelatedUser1, chatPartner1);
        Chat unrelatedChat3 = createChat(unrelatedUser1, chatPartner2);

        deactivateUser(userToDelete.getUserId());

        assertFalse(userRepository.existsById(userToDelete.getUserId()));
        assertFalse(chatRepository.existsById(chat1.getChatId()));
        assertFalse(chatRepository.existsById(chat2.getChatId()));

        assertTrue(chatRepository.existsById(unrelatedChat.getChatId()));
        assertTrue(chatRepository.existsById(unrelatedChat2.getChatId()));
        assertTrue(chatRepository.existsById(unrelatedChat3.getChatId()));
    }

    @Test
    void testUserDeletion_ShouldCascadeDeleteUserMessagesOnly() {
        String timestamp = String.valueOf(System.currentTimeMillis());
        User userToDelete = createUser("deleteUser_" + timestamp);
        User chatPartner = createUser("partner_" + timestamp);
        User unrelatedUser1 = createUser("unrelated1_" + timestamp);
        User unrelatedUser2 = createUser("unrelated2_" + timestamp);

        Chat chat = createChat(userToDelete, chatPartner);
        Chat unrelatedChat = createChat(unrelatedUser1, unrelatedUser2);

        Message userMessage = createMessage(chat, userToDelete, "Message from user to delete");
        Message partnerMessage = createMessage(chat, chatPartner, "Message from partner");
        Message unrelatedMessage = createMessage(unrelatedChat, unrelatedUser1, "Unrelated message");

        deactivateUser(userToDelete.getUserId());

        assertFalse(userRepository.existsById(userToDelete.getUserId()));
        assertFalse(messageRepository.existsById(userMessage.getMessageId()));
        assertFalse(messageRepository.existsById(partnerMessage.getMessageId()));
        assertFalse(chatRepository.existsById(chat.getChatId()));

        assertTrue(messageRepository.existsById(unrelatedMessage.getMessageId()));
        assertTrue(userRepository.existsById(chatPartner.getUserId()));
        assertTrue(userRepository.existsById(unrelatedUser1.getUserId()));
        assertTrue(userRepository.existsById(unrelatedUser2.getUserId()));
    }

    @Test
    void testUserDeletion_ShouldCascadeDeleteUserReactionsOnly() {
        String timestamp = String.valueOf(System.currentTimeMillis());
        User userToDelete = createUser("deleteUser_" + timestamp);
        User chatPartner = createUser("partner_" + timestamp);
        User unrelatedUser = createUser("unrelated_" + timestamp);

        Chat chat = createChat(userToDelete, chatPartner);
        Chat chat2 = createChat(chatPartner, unrelatedUser);

        Message userMessage = createMessage(chat, userToDelete, "User message");
        Message partnerMessage = createMessage(chat, chatPartner, "Partner message");

        createReaction(userToDelete, partnerMessage, MessageReact.LIKE);
        createReaction(chatPartner, userMessage, MessageReact.LIKE);

        deactivateUser(userToDelete.getUserId());

        assertFalse(userRepository.existsById(userToDelete.getUserId()));
        assertFalse(messageRepository.existsById(userMessage.getMessageId()));
        assertFalse(messageRepository.existsById(partnerMessage.getMessageId()));
        assertFalse(chatRepository.existsById(chat.getChatId()));

        assertTrue(userRepository.existsById(chatPartner.getUserId()));
        assertTrue(userRepository.existsById(unrelatedUser.getUserId()));
        assertTrue(chatRepository.existsById(chat2.getChatId()));
    }

    @Test
    void testUserDeletion_CompleteIntegrationTest() {
        String timestamp = String.valueOf(System.currentTimeMillis());
        User userToDelete = createUser("deleteUser_" + timestamp);
        User followed = createUser("followed_" + timestamp);
        User follower = createUser("follower_" + timestamp);
        User blocked = createUser("blocked_" + timestamp);
        User blocker = createUser("blocker_" + timestamp);
        User chatPartner = createUser("chatPartner_" + timestamp);

        Follow followRelation = createFollow(userToDelete, followed);
        Follow followedByRelation = createFollow(follower, userToDelete);
        Block blockRelation = createBlock(userToDelete, blocked);
        Block blockedByRelation = createBlock(blocker, userToDelete);

        Chat chat = createChat(userToDelete, chatPartner);

        Message userMessage = createMessage(chat, userToDelete, "Hello");
        Message partnerMessage = createMessage(chat, chatPartner, "Hi back");

        createReaction(userToDelete, partnerMessage, MessageReact.LIKE);
        createReaction(chatPartner, userMessage, MessageReact.LIKE);

        assertTrue(userRepository.existsById(userToDelete.getUserId()));
        assertTrue(followRepository.existsById(followRelation.getId()));
        assertTrue(followRepository.existsById(followedByRelation.getId()));
        assertTrue(blockRepository.existsById(blockRelation.getBlockId()));
        assertTrue(blockRepository.existsById(blockedByRelation.getBlockId()));
        assertTrue(chatRepository.existsById(chat.getChatId()));
        assertTrue(messageRepository.existsById(userMessage.getMessageId()));
        assertEquals(MessageReact.LIKE, userMessage.getReaction());
        assertEquals(MessageReact.LIKE, partnerMessage.getReaction());

        deactivateUser(userToDelete.getUserId());

        assertFalse(userRepository.existsById(userToDelete.getUserId()));
        assertFalse(followRepository.existsById(followRelation.getId()));
        assertFalse(followRepository.existsById(followedByRelation.getId()));
        assertFalse(blockRepository.existsById(blockRelation.getBlockId()));
        assertFalse(blockRepository.existsById(blockedByRelation.getBlockId()));
        assertFalse(messageRepository.existsById(userMessage.getMessageId()));
        assertFalse(chatRepository.existsById(chat.getChatId()));
        assertFalse(messageRepository.existsById(partnerMessage.getMessageId()));

        assertTrue(userRepository.existsById(followed.getUserId()));
        assertTrue(userRepository.existsById(follower.getUserId()));
        assertTrue(userRepository.existsById(blocked.getUserId()));
        assertTrue(userRepository.existsById(blocker.getUserId()));
        assertTrue(userRepository.existsById(chatPartner.getUserId()));
    }

    @Test
    void testUserDeletion_WithCircularFollowRelationships() {
        String timestamp = String.valueOf(System.currentTimeMillis());
        User userToDelete = createUser("deleteUser_" + timestamp);
        User userA = createUser("userA_" + timestamp);
        User userB = createUser("userB_" + timestamp);
        User userC = createUser("userC_" + timestamp);

        Follow followAB = createFollow(userA, userB);
        Follow followBC = createFollow(userB, userC);
        Follow followCA = createFollow(userC, userA);
        Follow userFollowsA = createFollow(userToDelete, userA);
        Follow aFollowsUser = createFollow(userA, userToDelete);
        Follow userFollowsB = createFollow(userToDelete, userB);

        long followCountBefore = followRepository.count();

        deactivateUser(userToDelete.getUserId());

        assertFalse(userRepository.existsById(userToDelete.getUserId()));
        assertFalse(followRepository.existsById(userFollowsA.getId()));
        assertFalse(followRepository.existsById(aFollowsUser.getId()));
        assertFalse(followRepository.existsById(userFollowsB.getId()));

        assertTrue(followRepository.existsById(followAB.getId()));
        assertTrue(followRepository.existsById(followBC.getId()));
        assertTrue(followRepository.existsById(followCA.getId()));

        assertEquals(followCountBefore - 3, followRepository.count());
    }

    @Test
    void testUserDeletion_WithComplexChatScenarios() {
        String timestamp = String.valueOf(System.currentTimeMillis());
        User userToDelete = createUser("deleteUser_" + timestamp);
        User partner1 = createUser("partner1_" + timestamp);
        User partner2 = createUser("partner2_" + timestamp);
        User partner3 = createUser("partner3_" + timestamp);

        Chat chat1 = createChat(userToDelete, partner1);
        Chat chat2 = createChat(userToDelete, partner2);
        Chat chat3 = createChat(partner2, partner3);

        Message userMsg1 = createMessage(chat1, userToDelete, "First message");
        Message partnerMsg1 = createMessage(chat1, partner1, "Reply 1");
        Message userMsg2 = createMessage(chat1, userToDelete, "Second message");

        Message userMsg3 = createMessage(chat2, userToDelete, "Message in chat2");
        Message partnerMsg2 = createMessage(chat2, partner2, "Reply in chat2");

        Message unrelatedMsg = createMessage(chat3, partner2, "Unrelated message");

        createReaction(userToDelete, partnerMsg1, MessageReact.LIKE);
        createReaction(userToDelete, partnerMsg2, MessageReact.LIKE);
        createReaction(partner1, userMsg1, MessageReact.LIKE);
        createReaction(partner2, userMsg3, MessageReact.LIKE);
        createReaction(partner3, unrelatedMsg, MessageReact.LIKE);

        deactivateUser(userToDelete.getUserId());

        assertFalse(userRepository.existsById(userToDelete.getUserId()));
        assertTrue(chatRepository.existsById(chat3.getChatId()));

        assertFalse(chatRepository.existsById(chat1.getChatId()));
        assertFalse(chatRepository.existsById(chat2.getChatId()));

        assertFalse(messageRepository.existsById(userMsg1.getMessageId()));
        assertFalse(messageRepository.existsById(userMsg2.getMessageId()));
        assertFalse(messageRepository.existsById(userMsg3.getMessageId()));

        assertFalse(messageRepository.existsById(partnerMsg1.getMessageId()));
        assertFalse(messageRepository.existsById(partnerMsg2.getMessageId()));
        assertTrue(messageRepository.existsById(unrelatedMsg.getMessageId()));
        assertEquals(MessageReact.LIKE,
                messageRepository.findById(unrelatedMsg.getMessageId()).orElseThrow().getReaction());
    }

    @Test
    void testUserDeletion_WithMessageHistoryAndReactions() {
        String timestamp = String.valueOf(System.currentTimeMillis());
        User userToDelete = createUser("deleteUser_" + timestamp);
        User chatPartner = createUser("chatPartner_" + timestamp);

        Chat chat = createChat(userToDelete, chatPartner);

        Message message1 = createMessage(chat, userToDelete, "Message 1");
        Message message2 = createMessage(chat, chatPartner, "Message 2");
        Message message3 = createMessage(chat, userToDelete, "Message 3");
        Message message4 = createMessage(chat, chatPartner, "Message 4");

        createReaction(userToDelete, message2, MessageReact.LIKE);
        createReaction(chatPartner, message1, MessageReact.LIKE);
        createReaction(chatPartner, message3, MessageReact.LIKE);

        deactivateUser(userToDelete.getUserId());

        assertFalse(userRepository.existsById(userToDelete.getUserId()));

        assertFalse(messageRepository.existsById(message1.getMessageId()));
        assertFalse(messageRepository.existsById(message2.getMessageId()));
        assertFalse(messageRepository.existsById(message3.getMessageId()));
        assertFalse(messageRepository.existsById(message4.getMessageId()));
    }

    @Test
    void testUserDeletion_DatabaseConsistencyAfterDeletion() {
        String timestamp = String.valueOf(System.currentTimeMillis());
        User userToDelete = createUser("deleteUser_" + timestamp);

        User[] followers = new User[3];
        User[] blocked = new User[2];
        User[] chatPartners = new User[4];

        for (int i = 0; i < followers.length; i++) {
            followers[i] = createUser("follower" + i + "_" + timestamp);
        }
        for (int i = 0; i < blocked.length; i++) {
            blocked[i] = createUser("blocked" + i + "_" + timestamp);
        }
        for (int i = 0; i < chatPartners.length; i++) {
            chatPartners[i] = createUser("chatPartner" + i + "_" + timestamp);
        }

        for (User follower : followers) {
            createFollow(follower, userToDelete);
            createFollow(userToDelete, follower);
        }

        for (User blockedUser : blocked) {
            createBlock(userToDelete, blockedUser);
        }

        for (User partner : chatPartners) {
            Chat chat = createChat(userToDelete, partner);

            Message userMsg = createMessage(chat, userToDelete, "Message to " + partner.getUsername());
            Message partnerMsg = createMessage(chat, partner, "Reply from " + partner.getUsername());

            createReaction(userToDelete, partnerMsg, MessageReact.LIKE);
            createReaction(partner, userMsg, MessageReact.LIKE);
        }

        long userCountBefore = userRepository.count();
        long followCountBefore = followRepository.count();
        long blockCountBefore = blockRepository.count();

        deactivateUser(userToDelete.getUserId());

        assertFalse(userRepository.existsById(userToDelete.getUserId()));

        assertEquals(userCountBefore - 1, userRepository.count());
        assertEquals(followCountBefore - (followers.length * 2L), followRepository.count());
        assertEquals(blockCountBefore - blocked.length, blockRepository.count());
    }

    @Test
    void testUserDeletion_SoftDeletesUserMedia() {
        String timestamp = String.valueOf(System.currentTimeMillis());
        User user = createUser("mediaUser_" + timestamp);
        Media media = mediaRepository.save(Media.builder()
                .userId(user.getUserId())
                .key("image/" + UUID.randomUUID() + "-test.jpg")
                .type("image/jpeg")
                .format("jpg")
                .purpose(MediaPurpose.PET_GALLERY)
                .fileSizeBytes(2048L)
                .uploadedAt(Instant.now())
                .build());
        UUID mediaId = media.getMediaId();
        entityManager.flush();

        assertTrue(mediaRepository.findById(mediaId).isPresent());

        deactivateUser(user.getUserId());

        assertFalse(mediaRepository.findById(mediaId).isPresent());
        Number deletedRows = (Number) entityManager.createNativeQuery(
                        "SELECT COUNT(*) FROM media WHERE media_id = :mediaId AND deleted_at IS NOT NULL")
                .setParameter("mediaId", mediaId)
                .getSingleResult();
        assertEquals(1L, deletedRows.longValue());
    }

    @Test
    void testUserDeletion_SoftDeletesUserNotifications() {
        String timestamp = String.valueOf(System.currentTimeMillis());
        User user = createUser("notifUser_" + timestamp);
        User other = createUser("notifOther_" + timestamp);

        Notification mine = notificationRepository.save(TestDataUtil.createTestNotification(
                user.getUserId(), NotificationType.NEW_FOLLOWER, "followed you",
                NotificationStatus.UNREAD, Instant.now()));
        Notification theirs = notificationRepository.save(TestDataUtil.createTestNotification(
                other.getUserId(), NotificationType.NEW_FOLLOWER, "followed you",
                NotificationStatus.UNREAD, Instant.now()));
        entityManager.flush();

        deactivateUser(user.getUserId());

        assertFalse(notificationRepository.existsById(mine.getNotificationId()));
        assertTrue(notificationRepository.existsById(theirs.getNotificationId()));
    }

    @Test
    void deletingUser_removesAllActivitiesReactionsAndNotificationsReferencingTheirPets() {
        String timestamp = String.valueOf(System.currentTimeMillis());
        User deletedOwner = createUser("activityDeleted_" + timestamp);
        User survivingOwner = createUser("activitySurvivor_" + timestamp);
        User reactor = createUser("activityReactor_" + timestamp);
        User unrelatedOwner = createUser("activityUnrelated_" + timestamp);

        Pet deletedPet = petRepository.save(TestDataUtil.createTestPet(
                deletedOwner.getUserId(), "Deleted pet", PetSpecies.DOG, Gender.MALE, 24));
        Pet survivingPet = petRepository.save(TestDataUtil.createTestPet(
                survivingOwner.getUserId(), "Surviving pet", PetSpecies.DOG, Gender.FEMALE, 24));
        Pet unrelatedPet = petRepository.save(TestDataUtil.createTestPet(
                unrelatedOwner.getUserId(), "Unrelated pet", PetSpecies.CAT, Gender.FEMALE, 18));

        Activity deletedOwnerActivity = activityRepository.save(Activity.builder()
                .authorId(deletedOwner.getUserId())
                .type(ActivityType.NEW_PET)
                .subjectPetId(deletedPet.getPetId())
                .build());
        Activity referencedPetActivity = activityRepository.save(Activity.builder()
                .authorId(survivingOwner.getUserId())
                .type(ActivityType.MATCHED)
                .matchId(UUID.randomUUID())
                .subjectPetId(survivingPet.getPetId())
                .partnerPetId(deletedPet.getPetId())
                .partnerOwnerId(deletedOwner.getUserId())
                .build());
        Activity unrelatedActivity = activityRepository.save(Activity.builder()
                .authorId(unrelatedOwner.getUserId())
                .type(ActivityType.NEW_PET)
                .subjectPetId(unrelatedPet.getPetId())
                .build());

        ActivityReaction reactionOnDeletedOwnerActivity = activityReactionRepository.save(ActivityReaction.builder()
                .activityId(deletedOwnerActivity.getId())
                .userId(reactor.getUserId())
                .reactionType(ActivityReactionType.LIKE)
                .build());
        ActivityReaction reactionOnReferencedPetActivity = activityReactionRepository.save(ActivityReaction.builder()
                .activityId(referencedPetActivity.getId())
                .userId(reactor.getUserId())
                .reactionType(ActivityReactionType.LOVE)
                .build());
        ActivityReaction unrelatedReaction = activityReactionRepository.save(ActivityReaction.builder()
                .activityId(unrelatedActivity.getId())
                .userId(reactor.getUserId())
                .reactionType(ActivityReactionType.HAHA)
                .build());

        Notification referencedPetNotification = notificationRepository.save(Notification.builder()
                .initiatorId(reactor.getUserId())
                .recipientId(survivingOwner.getUserId())
                .type(NotificationType.PET_PARTNER_MATCH)
                .message("Referenced deleted pet")
                .status(NotificationStatus.UNREAD)
                .payload(new HashMap<>(Map.of(
                        NotificationPayloadKeys.PET_ID, deletedPet.getPetId().toString())))
                .build());
        Notification unrelatedNotification = notificationRepository.save(Notification.builder()
                .initiatorId(reactor.getUserId())
                .recipientId(unrelatedOwner.getUserId())
                .type(NotificationType.PET_PARTNER_MATCH)
                .message("Unrelated pet")
                .status(NotificationStatus.UNREAD)
                .payload(new HashMap<>(Map.of(
                        NotificationPayloadKeys.PET_ID, unrelatedPet.getPetId().toString())))
                .build());
        entityManager.flush();

        deactivateUser(deletedOwner.getUserId());

        assertFalse(activityRepository.existsById(deletedOwnerActivity.getId()));
        assertFalse(activityRepository.existsById(referencedPetActivity.getId()));
        assertFalse(activityReactionRepository.existsById(reactionOnDeletedOwnerActivity.getId()));
        assertFalse(activityReactionRepository.existsById(reactionOnReferencedPetActivity.getId()));
        assertFalse(notificationRepository.existsById(referencedPetNotification.getNotificationId()));
        assertFalse(petRepository.existsById(deletedPet.getPetId()));

        assertTrue(activityRepository.existsById(unrelatedActivity.getId()));
        assertTrue(activityReactionRepository.existsById(unrelatedReaction.getId()));
        assertTrue(notificationRepository.existsById(unrelatedNotification.getNotificationId()));
        assertTrue(petRepository.existsById(survivingPet.getPetId()));
        assertTrue(petRepository.existsById(unrelatedPet.getPetId()));
        assertTrue(userRepository.existsById(survivingOwner.getUserId()));
        assertTrue(userRepository.existsById(reactor.getUserId()));
        assertTrue(userRepository.existsById(unrelatedOwner.getUserId()));
    }

    @Test
    void softDeletedUser_isHiddenFromQueriesButRowRemains() {
        String timestamp = String.valueOf(System.currentTimeMillis());
        User user = createUser("softUser_" + timestamp);
        UUID userId = user.getUserId();
        String email = user.getEmail();

        deactivateUser(userId);

        assertFalse(userRepository.existsById(userId));
        assertTrue(userRepository.existsByEmailIncludingDeleted(email));
    }

    @Test
    void unfollowThenRefollow_restoresTheSameRow() {
        String timestamp = String.valueOf(System.currentTimeMillis());
        User follower = createUser("follower_" + timestamp);
        User followed = createUser("followed_" + timestamp);

        Follow follow = createFollow(follower, followed);
        UUID followId = follow.getId();
        entityManager.flush();

        followRepository.delete(follow);
        entityManager.flush();
        entityManager.clear();
        assertFalse(followRepository.existsById(followId));
        assertTrue(followRepository.existsIncludingDeleted(follower.getUserId(), followed.getUserId()));

        followRepository.restore(follower.getUserId(), followed.getUserId());
        entityManager.flush();
        entityManager.clear();
        assertTrue(followRepository.existsById(followId));
        assertEquals(1, followRepository.count());
    }

    // Helpers: persist TestDataUtil factories (id-based associations).

    private User createUser(String username) {
        return userRepository.save(TestDataUtil.createTestUser(username));
    }

    private Follow createFollow(User follower, User followed) {
        return followRepository.save(TestDataUtil.follow(follower.getUserId(), followed.getUserId()));
    }

    private Block createBlock(User blocker, User blocked) {
        return blockRepository.save(TestDataUtil.block(blocker.getUserId(), blocked.getUserId()));
    }

    private Chat createChat(User user1, User user2) {
        return chatRepository.save(TestDataUtil.chat(user1.getUserId(), user2.getUserId()));
    }

    private Message createMessage(Chat chat, User sender, String content) {
        return messageRepository.save(TestDataUtil.message(chat.getChatId(), sender.getUserId(), content));
    }

    private Message createReaction(User user, Message message, MessageReact reactionType) {
        if (message.getSenderId().equals(user.getUserId())) {
            throw new IllegalArgumentException("A sender cannot react to their own message");
        }
        message.setReaction(reactionType);
        return messageRepository.save(message);
    }
}
