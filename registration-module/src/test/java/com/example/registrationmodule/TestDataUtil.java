package com.example.registrationmodule;

import com.example.registrationmodule.model.dto.pet.PetDTO;
import com.example.registrationmodule.model.entity.user_management.Admin;
import com.example.registrationmodule.model.entity.friends_and_chats.Block;
import com.example.registrationmodule.model.entity.friends_and_chats.Chat;
import com.example.registrationmodule.model.entity.friends_and_chats.Follow;
import com.example.registrationmodule.model.entity.friends_and_chats.FriendRequest;
import com.example.registrationmodule.model.entity.friends_and_chats.Friendship;
import com.example.registrationmodule.model.entity.friends_and_chats.Message;
import com.example.registrationmodule.model.entity.friends_and_chats.MessageReaction;
import com.example.registrationmodule.model.entity.notification.Notification;
import com.example.registrationmodule.model.entity.user_management.Pet;
import com.example.registrationmodule.model.entity.user_management.User;
import com.example.registrationmodule.model.entity.friends_and_chats.UserChat;
import com.example.registrationmodule.model.enumeration.AdminRole;
import com.example.registrationmodule.model.enumeration.Gender;
import com.example.registrationmodule.model.enumeration.MessageReact;
import com.example.registrationmodule.model.enumeration.MessageStatus;
import com.example.registrationmodule.model.enumeration.NotificationStatus;
import com.example.registrationmodule.model.enumeration.NotificationType;
import com.example.registrationmodule.model.enumeration.PetSpecies;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public class TestDataUtil {
    public TestDataUtil() {
    }

    public static User createTestUser(String username) {
        return createTestUser(username, false);
    }

    public static User createTestUser(String username, boolean online) {
        return User.builder()
                .username(username)
                .password("Password123#")
                .loginTimes(0)
                .email(username + "@gmail.com")
                .latitude(35.8617)
                .longitude(104.1954)
                .name("Test User")
                .bio("I love pets!")
                .profilePictureURL("http://example.com/profile.jpg")
                .phoneNumber("1234567890")
                .verified(true)
                .online(online)
                .isBlocked(false)
                .build();
    }

    public static Friendship friendship(User user1, User user2) {
        if (user1.getUserId().compareTo(user2.getUserId()) > 0) {
            User temp = user1;
            user1 = user2;
            user2 = temp;
        }
        long now = System.currentTimeMillis();
        return Friendship.builder()
                .user1(user1)
                .user2(user2)
                .createdAt(new Timestamp(now))
                .build();
    }

    public static Follow follow(User follower, User followed) {
        return Follow.builder()
                .follower(follower)
                .followed(followed)
                .createdAt(new Timestamp(System.currentTimeMillis()))
                .build();
    }

    public static Block block(User blocker, User blocked) {
        return Block.builder()
                .blocker(blocker)
                .blocked(blocked)
                .createdAt(new Timestamp(System.currentTimeMillis()))
                .build();
    }

    public static FriendRequest friendRequest(User sender, User receiver) {
        return FriendRequest.builder()
                .sender(sender)
                .receiver(receiver)
                .createdAt(new Timestamp(System.currentTimeMillis()))
                .build();
    }

    public static Chat chat(User user1, User user2) {
        return Chat.builder()
                .user1(user1)
                .user2(user2)
                .build();
    }

    public static UserChat userChat(Chat chat, User user) {
        return UserChat.builder()
                .chat(chat)
                .user(user)
                .pinned(false)
                .unread(0)
                .muted(false)
                .build();
    }

    public static Message message(Chat chat, User sender, String content) {
        return Message.builder()
                .chat(chat)
                .sender(sender)
                .content(content)
                .isFile(false)
                .status(MessageStatus.SENT)
                .isEdited(false)
                .build();
    }

    public static Message messageWithReply(Chat chat, User sender, String content, Message replyTo) {
        return Message.builder()
                .chat(chat)
                .sender(sender)
                .content(content)
                .replyTo(replyTo)
                .isFile(false)
                .status(MessageStatus.SENT)
                .isEdited(false)
                .build();
    }

    public static MessageReaction messageReaction(User user, Message message, MessageReact reactionType) {
        return MessageReaction.builder()
                .user(user)
                .message(message)
                .reactionType(reactionType)
                .build();
    }

    public static Admin createAdmin(String username) {
        return Admin.builder().
                username(username)
                .password("Password123#")
                .role(AdminRole.ADMIN)
                .build();
    }

    public static Admin createSuperAdmin(String username) {
        return Admin.builder().
                username(username)
                .password("Password123#")
                .role(AdminRole.SUPER_ADMIN)
                .build();
    }
    public static Pet createTestPet(User owner) {
        return Pet.builder()
                .name("Fluffy")
                .description("Very friendly, loves snacks")
                .gender(Gender.FEMALE)
                .dateOfBirth(LocalDate.now().minusYears(2))
                .breed("Golden Retriever")
                .species(PetSpecies.DOG)
                .user(owner)
                .build();
    }
    public static PetDTO createPetDTO(String name, PetSpecies species, Gender gender) {
        PetDTO dto = new PetDTO();
        dto.setName(name);
        dto.setSpecies(species);
        dto.setGender(gender);
        dto.setDateOfBirth(LocalDate.now().minusYears(1));
        dto.setBreed("Test Breed");
        dto.setDescription("Test description");
        dto.setMyVaccinesURLs(List.of("https://example.com/vaccine.jpg"));
        dto.setMyPicturesURLs(List.of("https://example.com/picture.jpg"));
        return dto;
    }

    public static Pet createTestPet(String name, PetSpecies species, Gender gender, int ageInMonths) {
        LocalDate dateOfBirth = LocalDate.now().minusMonths(ageInMonths);
        return Pet.builder()
                .name(name)
                .species(species)
                .gender(gender)
                .dateOfBirth(dateOfBirth)
                .breed("Test Breed")
                .description("Test pet description")
                .myVaccinesURLs(List.of("https://example.com/vaccine.jpg"))
                .myPicturesURLs(List.of("https://example.com/picture.jpg"))
                .build();
    }

    /** Pet with owning user — required whenever persisting a {@link Pet} (non-null FK). */
    public static Pet createTestPet(User owner, String name, PetSpecies species, Gender gender, int ageInMonths) {
        Pet pet = createTestPet(name, species, gender, ageInMonths);
        pet.setUser(owner);
        return pet;
    }

    public static Notification createTestNotification(UUID recipientId, NotificationType notificationType, String message, NotificationStatus notificationStatus, Instant instant){
        return Notification.builder()
                .recipientId(recipientId)
                .initiatorId(recipientId)
                .type(notificationType)
                .message(message)
                .status(notificationStatus)
                .createdAt(instant)
                .build();
    }
}
