package com.example.fauna.user.controller;

import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.entity.MessageReaction;
import com.example.fauna.chat.model.entity.UserChat;
import com.example.fauna.chat.model.enums.MessageReact;
import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.chat.repository.MessageReactionRepository;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.chat.repository.UserChatRepository;
import com.example.fauna.cloud.model.entity.Media;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.cloud.repository.MediaRepository;
import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.model.enums.NotificationStatus;
import com.example.fauna.notification.model.enums.NotificationType;
import com.example.fauna.notification.repository.NotificationRepository;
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
    @Autowired private UserChatRepository userChatRepository;
    @Autowired private MessageRepository messageRepository;
    @Autowired private MessageReactionRepository messageReactionRepository;
    @Autowired private MediaRepository mediaRepository;
    @Autowired private NotificationRepository notificationRepository;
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

        UserChat userChat1 = createUserChat(chat1, userToDelete);
        UserChat partnerChat1 = createUserChat(chat1, chatPartner1);
        UserChat userChat2 = createUserChat(chat2, userToDelete);
        UserChat partnerChat2 = createUserChat(chat2, chatPartner2);
        UserChat unrelatedUserChat1 = createUserChat(unrelatedChat, unrelatedUser1);
        UserChat unrelatedUserChat2 = createUserChat(unrelatedChat, unrelatedUser2);
        UserChat unrelatedUserChat3 = createUserChat(unrelatedChat2, unrelatedUser1);
        UserChat unrelatedUserChat4 = createUserChat(unrelatedChat2, chatPartner1);

        deactivateUser(userToDelete.getUserId());

        assertFalse(userRepository.existsById(userToDelete.getUserId()));
        assertFalse(userChatRepository.existsById(userChat1.getUserChatId()));
        assertFalse(userChatRepository.existsById(userChat2.getUserChatId()));
        assertFalse(userChatRepository.existsById(partnerChat1.getUserChatId()));
        assertFalse(userChatRepository.existsById(partnerChat2.getUserChatId()));
        assertFalse(chatRepository.existsById(chat1.getChatId()));
        assertFalse(chatRepository.existsById(chat2.getChatId()));

        assertTrue(chatRepository.existsById(unrelatedChat.getChatId()));
        assertTrue(chatRepository.existsById(unrelatedChat2.getChatId()));
        assertTrue(chatRepository.existsById(unrelatedChat3.getChatId()));
        assertTrue(userChatRepository.existsById(unrelatedUserChat1.getUserChatId()));
        assertTrue(userChatRepository.existsById(unrelatedUserChat2.getUserChatId()));
        assertTrue(userChatRepository.existsById(unrelatedUserChat3.getUserChatId()));
        assertTrue(userChatRepository.existsById(unrelatedUserChat4.getUserChatId()));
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

        createUserChat(chat, userToDelete);
        createUserChat(chat, chatPartner);
        createUserChat(unrelatedChat, unrelatedUser1);
        createUserChat(unrelatedChat, unrelatedUser2);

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
        createUserChat(chat, userToDelete);
        createUserChat(chat, chatPartner);
        createUserChat(chat2, chatPartner);
        createUserChat(chat2, unrelatedUser);

        Message userMessage = createMessage(chat, userToDelete, "User message");
        Message partnerMessage = createMessage(chat, chatPartner, "Partner message");

        MessageReaction userReaction = createReaction(userToDelete, partnerMessage, MessageReact.LIKE);
        MessageReaction partnerReaction = createReaction(chatPartner, userMessage, MessageReact.LIKE);

        deactivateUser(userToDelete.getUserId());

        assertFalse(userRepository.existsById(userToDelete.getUserId()));
        assertFalse(messageReactionRepository.existsById(userReaction.getMessageReactionId()));
        assertFalse(messageReactionRepository.existsById(partnerReaction.getMessageReactionId()));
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
        UserChat userChat = createUserChat(chat, userToDelete);
        UserChat partnerChat = createUserChat(chat, chatPartner);

        Message userMessage = createMessage(chat, userToDelete, "Hello");
        Message partnerMessage = createMessage(chat, chatPartner, "Hi back");

        MessageReaction userReaction = createReaction(userToDelete, partnerMessage, MessageReact.LIKE);
        MessageReaction partnerReaction = createReaction(chatPartner, userMessage, MessageReact.LIKE);

        assertTrue(userRepository.existsById(userToDelete.getUserId()));
        assertTrue(followRepository.existsById(followRelation.getId()));
        assertTrue(followRepository.existsById(followedByRelation.getId()));
        assertTrue(blockRepository.existsById(blockRelation.getBlockId()));
        assertTrue(blockRepository.existsById(blockedByRelation.getBlockId()));
        assertTrue(chatRepository.existsById(chat.getChatId()));
        assertTrue(userChatRepository.existsById(userChat.getUserChatId()));
        assertTrue(messageRepository.existsById(userMessage.getMessageId()));
        assertTrue(messageReactionRepository.existsById(userReaction.getMessageReactionId()));

        deactivateUser(userToDelete.getUserId());

        assertFalse(userRepository.existsById(userToDelete.getUserId()));
        assertFalse(followRepository.existsById(followRelation.getId()));
        assertFalse(followRepository.existsById(followedByRelation.getId()));
        assertFalse(blockRepository.existsById(blockRelation.getBlockId()));
        assertFalse(blockRepository.existsById(blockedByRelation.getBlockId()));
        assertFalse(userChatRepository.existsById(userChat.getUserChatId()));
        assertFalse(messageRepository.existsById(userMessage.getMessageId()));
        assertFalse(messageReactionRepository.existsById(userReaction.getMessageReactionId()));
        assertFalse(userChatRepository.existsById(partnerChat.getUserChatId()));
        assertFalse(chatRepository.existsById(chat.getChatId()));
        assertFalse(messageRepository.existsById(partnerMessage.getMessageId()));
        assertFalse(messageReactionRepository.existsById(partnerReaction.getMessageReactionId()));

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

        UserChat userChat1 = createUserChat(chat1, userToDelete);
        UserChat partnerChat1 = createUserChat(chat1, partner1);
        UserChat userChat2 = createUserChat(chat2, userToDelete);
        UserChat partnerChat2 = createUserChat(chat2, partner2);
        UserChat unrelatedChat3_1 = createUserChat(chat3, partner2);
        UserChat unrelatedChat3_2 = createUserChat(chat3, partner3);

        Message userMsg1 = createMessage(chat1, userToDelete, "First message");
        Message partnerMsg1 = createMessage(chat1, partner1, "Reply 1");
        Message userMsg2 = createMessage(chat1, userToDelete, "Second message");

        Message userMsg3 = createMessage(chat2, userToDelete, "Message in chat2");
        Message partnerMsg2 = createMessage(chat2, partner2, "Reply in chat2");

        Message unrelatedMsg = createMessage(chat3, partner2, "Unrelated message");

        MessageReaction userReaction1 = createReaction(userToDelete, partnerMsg1, MessageReact.LIKE);
        MessageReaction userReaction2 = createReaction(userToDelete, partnerMsg2, MessageReact.LIKE);
        createReaction(partner1, userMsg1, MessageReact.LIKE);
        createReaction(partner2, userMsg3, MessageReact.LIKE);
        MessageReaction unrelatedReaction = createReaction(partner3, unrelatedMsg, MessageReact.LIKE);

        deactivateUser(userToDelete.getUserId());

        assertFalse(userRepository.existsById(userToDelete.getUserId()));

        assertFalse(userChatRepository.existsById(userChat1.getUserChatId()));
        assertFalse(userChatRepository.existsById(userChat2.getUserChatId()));
        assertFalse(userChatRepository.existsById(partnerChat1.getUserChatId()));
        assertFalse(userChatRepository.existsById(partnerChat2.getUserChatId()));

        assertTrue(userChatRepository.existsById(unrelatedChat3_1.getUserChatId()));
        assertTrue(userChatRepository.existsById(unrelatedChat3_2.getUserChatId()));
        assertTrue(chatRepository.existsById(chat3.getChatId()));

        assertFalse(chatRepository.existsById(chat1.getChatId()));
        assertFalse(chatRepository.existsById(chat2.getChatId()));

        assertFalse(messageRepository.existsById(userMsg1.getMessageId()));
        assertFalse(messageRepository.existsById(userMsg2.getMessageId()));
        assertFalse(messageRepository.existsById(userMsg3.getMessageId()));

        assertFalse(messageRepository.existsById(partnerMsg1.getMessageId()));
        assertFalse(messageRepository.existsById(partnerMsg2.getMessageId()));
        assertTrue(messageRepository.existsById(unrelatedMsg.getMessageId()));

        assertFalse(messageReactionRepository.existsById(userReaction1.getMessageReactionId()));
        assertFalse(messageReactionRepository.existsById(userReaction2.getMessageReactionId()));

        assertTrue(messageReactionRepository.existsById(unrelatedReaction.getMessageReactionId()));
    }

    @Test
    void testUserDeletion_WithMessageThreadsAndReplyChains() {
        String timestamp = String.valueOf(System.currentTimeMillis());
        User userToDelete = createUser("deleteUser_" + timestamp);
        User chatPartner = createUser("chatPartner_" + timestamp);

        Chat chat = createChat(userToDelete, chatPartner);
        createUserChat(chat, userToDelete);
        createUserChat(chat, chatPartner);

        Message originalMsg = createMessage(chat, userToDelete, "Original message");
        Message reply1 = createReply(chat, chatPartner, "Reply 1", originalMsg);
        Message reply2 = createReply(chat, userToDelete, "Reply 2", reply1);
        Message reply3 = createReply(chat, chatPartner, "Reply 3", reply2);

        MessageReaction userReactionOnReply1 = createReaction(userToDelete, reply1, MessageReact.LIKE);
        MessageReaction partnerReactionOnOriginal = createReaction(chatPartner, originalMsg, MessageReact.LIKE);
        MessageReaction partnerReactionOnReply2 = createReaction(chatPartner, reply2, MessageReact.LIKE);

        deactivateUser(userToDelete.getUserId());

        assertFalse(userRepository.existsById(userToDelete.getUserId()));

        assertFalse(messageRepository.existsById(originalMsg.getMessageId()));
        assertFalse(messageRepository.existsById(reply2.getMessageId()));
        assertFalse(messageRepository.existsById(reply1.getMessageId()));
        assertFalse(messageRepository.existsById(reply3.getMessageId()));

        assertFalse(messageReactionRepository.existsById(userReactionOnReply1.getMessageReactionId()));
        assertFalse(messageReactionRepository.existsById(partnerReactionOnOriginal.getMessageReactionId()));
        assertFalse(messageReactionRepository.existsById(partnerReactionOnReply2.getMessageReactionId()));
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
            createUserChat(chat, userToDelete);
            createUserChat(chat, partner);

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

    private UserChat createUserChat(Chat chat, User user) {
        return userChatRepository.save(TestDataUtil.userChat(chat.getChatId(), user.getUserId()));
    }

    private Message createMessage(Chat chat, User sender, String content) {
        return messageRepository.save(TestDataUtil.message(chat.getChatId(), sender.getUserId(), content));
    }

    private Message createReply(Chat chat, User sender, String content, Message replyTo) {
        Message message = TestDataUtil.message(chat.getChatId(), sender.getUserId(), content);
        message.setReplyToId(replyTo.getMessageId());
        return messageRepository.save(message);
    }

    private MessageReaction createReaction(User user, Message message, MessageReact reactionType) {
        return messageReactionRepository.save(
                TestDataUtil.messageReaction(user.getUserId(), message.getMessageId(), reactionType));
    }
}
