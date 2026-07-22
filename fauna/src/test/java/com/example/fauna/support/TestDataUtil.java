package com.example.fauna.support;

import com.example.fauna.admin.model.entity.Admin;
import com.example.fauna.admin.model.enums.AdminRole;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.entity.MessageReaction;
import com.example.fauna.chat.model.entity.UserChat;
import com.example.fauna.chat.model.enums.MessageReact;
import com.example.fauna.chat.model.enums.MessageStatus;
import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.model.enums.NotificationStatus;
import com.example.fauna.notification.model.enums.NotificationType;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.social.model.entity.Block;
import com.example.fauna.social.model.entity.Follow;
import com.example.fauna.user.model.entity.User;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Shared factory helpers for integration tests, built against the current entity model
 * (id-based associations, no JPA relationships). Prefer building entities inline in pure
 * unit tests; this is for {@code @SpringBootTest} tests that persist through repositories.
 */
public final class TestDataUtil {

    public static final String DEFAULT_PASSWORD = "Password123#";

    private TestDataUtil() {
    }

    public static User createTestUser(String username) {
        return createTestUser(username, 35.8617, 104.1954);
    }

    public static User createTestUser(String username, double latitude, double longitude) {
        return User.builder()
                .username(username)
                .email(username + "@example.com")
                .password(DEFAULT_PASSWORD)
                .name("Test " + username)
                .bio("I love pets!")
                .verified(true)
                .isBlocked(false)
                .latitude(latitude)
                .longitude(longitude)
                .build();
    }

    public static Pet createTestPet(UUID ownerId, String name, PetSpecies species, Gender gender, int ageInMonths) {
        return Pet.builder()
                .name(name)
                .description("Test pet description")
                .gender(gender)
                .dateOfBirth(LocalDate.now().minusMonths(ageInMonths))
                .breed("LABRADOR_RETRIEVER")
                .species(species)
                .userId(ownerId)
                .build();
    }

    public static Admin createAdmin(String username) {
        return Admin.builder().username(username).password(DEFAULT_PASSWORD).role(AdminRole.ADMIN).build();
    }

    public static Admin createSuperAdmin(String username) {
        return Admin.builder().username(username).password(DEFAULT_PASSWORD).role(AdminRole.SUPER_ADMIN).build();
    }

    public static Follow follow(UUID followerId, UUID followedId) {
        return Follow.builder().followerId(followerId).followedId(followedId).createdAt(Instant.now()).build();
    }

    public static Block block(UUID blockerId, UUID blockedId) {
        return Block.builder().blockerId(blockerId).blockedId(blockedId).createdAt(Instant.now()).build();
    }

    public static Chat chat(UUID user1Id, UUID user2Id) {
        return Chat.builder()
                .user1Id(user1Id)
                .user2Id(user2Id)
                .createdAt(Instant.now())
                .lastMessageTimestamp(Instant.now())
                .build();
    }

    public static UserChat userChat(UUID chatId, UUID userId) {
        return UserChat.builder().chatId(chatId).userId(userId).pinned(false).unread(0).muted(false).build();
    }

    public static Message message(UUID chatId, UUID senderId, String content) {
        return Message.builder()
                .chatId(chatId)
                .senderId(senderId)
                .content(content)
                .isFile(false)
                .status(MessageStatus.SENT)
                .isEdited(false)
                .sentAt(Instant.now())
                .build();
    }

    public static MessageReaction messageReaction(UUID userId, UUID messageId, MessageReact reactionType) {
        return MessageReaction.builder().userId(userId).messageId(messageId).reactionType(reactionType).build();
    }

    public static Notification createTestNotification(UUID recipientId, NotificationType type, String message,
                                                      NotificationStatus status, Instant createdAt) {
        return Notification.builder()
                .recipientId(recipientId)
                .initiatorId(recipientId)
                .entityId(UUID.randomUUID())
                .type(type)
                .message(message)
                .status(status)
                .createdAt(createdAt)
                .build();
    }
}
