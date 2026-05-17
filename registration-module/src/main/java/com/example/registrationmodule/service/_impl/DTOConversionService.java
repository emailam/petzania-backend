package com.example.registrationmodule.service._impl;

import com.example.registrationmodule.exception.user.UserNotFound;
import com.example.registrationmodule.model.dto.admin.AdminDTO;
import com.example.registrationmodule.model.dto.media.MediaDTO;
import com.example.registrationmodule.model.dto.media.MediaResponseDTO;
import com.example.registrationmodule.model.dto.notification.NotificationDTO;
import com.example.registrationmodule.model.dto.pet.PetDTO;
import com.example.registrationmodule.model.dto.petpost.PetPostDTO;
import com.example.registrationmodule.model.dto.user.RegisterUserDTO;
import com.example.registrationmodule.model.dto.user.UpdateUserProfileDto;
import com.example.registrationmodule.model.dto.user.UserProfileDTO;
import com.example.registrationmodule.model.dto.chat.ChatDTO;
import com.example.registrationmodule.model.dto.friend.BlockDTO;
import com.example.registrationmodule.model.dto.friend.FollowDTO;
import com.example.registrationmodule.model.dto.friend.FriendDTO;
import com.example.registrationmodule.model.dto.friend.FriendRequestDTO;
import com.example.registrationmodule.model.dto.message.MessageDTO;
import com.example.registrationmodule.model.dto.chat.UserChatDTO;
import com.example.registrationmodule.model.dto.message.MessageReactionDTO;
import com.example.registrationmodule.model.dto.user.UserDTO;
import com.example.registrationmodule.model.entity.adoption_and_breeding.PetPost;
import com.example.registrationmodule.model.entity.friends_and_chats.*;
import com.example.registrationmodule.model.entity.notification.Notification;
import com.example.registrationmodule.model.entity.user_management.Admin;
import com.example.registrationmodule.model.entity.user_management.Media;
import com.example.registrationmodule.model.entity.user_management.Pet;
import com.example.registrationmodule.model.entity.user_management.User;

import com.example.registrationmodule.repository.user_management.UserRepository;
import com.example.registrationmodule.service.IDTOConversionService;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@AllArgsConstructor
@Transactional
public class DTOConversionService implements IDTOConversionService {

    private final UserRepository userRepository;

    @Override
    public UserProfileDTO mapToUserProfileDto(User user) {
        if (user == null) {
            return null;
        }

        return new UserProfileDTO(
                user.getUserId(),
                user.getUsername(),
                user.getEmail().toLowerCase(),
                user.getName(),
                user.getLoginTimes(),
                user.getBio(),
                user.getProfilePictureURL(),
                user.getPhoneNumber(),
                user.getMyPets() != null ?
                        user.getMyPets().stream().map(this::mapToPetDto).collect(Collectors.toList())
                        : new ArrayList<>(),
                user.isBlocked(),
                user.isOnline()
        );
    }


    @Override
    public User mapToUser(UpdateUserProfileDto updateUserProfileDto) {
        User user = new User();
        user.setName(updateUserProfileDto.getName());
        user.setBio(updateUserProfileDto.getBio());
        user.setProfilePictureURL(updateUserProfileDto.getProfilePictureURL());
        user.setPhoneNumber(updateUserProfileDto.getPhoneNumber());
        return user;
    }

    @Override
    public Admin mapToAdmin(AdminDTO adminDTO) {
        Admin admin = new Admin();
        admin.setUsername(adminDTO.getUsername());
        admin.setPassword(adminDTO.getPassword());
        admin.setRole(adminDTO.getAdminRole());
        return admin;
    }

    @Override
    public AdminDTO mapToAdminDTO(Admin admin) {
        if (admin == null) {
            return null;
        }

        return new AdminDTO(
                admin.getAdminId(),
                admin.getUsername(),
                admin.getPassword(),
                admin.getRole()
        );
    }

    @Override
    public PetDTO mapToPetDto(Pet pet) {
        if (pet == null) {
            return null;
        }
        return new PetDTO(
                pet.getPetId(),
                pet.getName(),
                pet.getDescription(),
                pet.getGender(),
                pet.getDateOfBirth(),
                getPetAge(pet.getDateOfBirth()), // Calculate age
                pet.getBreed(),
                pet.getSpecies(),
                pet.getMyVaccinesURLs() != null ? pet.getMyVaccinesURLs() : new ArrayList<>(),
                pet.getMyPicturesURLs() != null ? pet.getMyPicturesURLs() : new ArrayList<>(),
                pet.getUser().getUserId()
        );
    }

    @Override
    public Pet mapToPet(PetDTO petDto) {
        Pet pet = new Pet();

        pet.setName(petDto.getName());
        pet.setDescription(petDto.getDescription());
        pet.setGender(petDto.getGender());
        pet.setDateOfBirth(petDto.getDateOfBirth());
        pet.setBreed(petDto.getBreed());
        pet.setSpecies(petDto.getSpecies());
        pet.setMyVaccinesURLs(petDto.getMyVaccinesURLs());
        pet.setMyPicturesURLs(petDto.getMyPicturesURLs());

        User user = userRepository.findById(petDto.getUserId())
                .orElseThrow(() -> new UserNotFound("User not found"));
        pet.setUser(user);

        return pet;
    }

    @Override
    public User mapToUser(RegisterUserDTO registerUserDTO) {
        User user = new User();
        user.setUsername(registerUserDTO.getUsername());
        user.setEmail(registerUserDTO.getEmail().toLowerCase());
        user.setPassword(registerUserDTO.getPassword());
        return user;
    }

    @Override
    public Media mapToMedia(MediaDTO mediaDTO) {
        Media media = new Media();
        media.setKey(mediaDTO.getKey());
        media.setFormat(mediaDTO.getFormat());
        media.setType(mediaDTO.getType());
        media.setUploadedAt(mediaDTO.getUploadedAt());
        return media;
    }

    @Override
    public MediaResponseDTO mediaToDto(Media media) {
        return MediaResponseDTO.builder()
                .mediaId(media.getMediaId())
                .key(media.getKey())
                .type(media.getType())
                .format(media.getFormat())
                .uploadedAt(media.getUploadedAt())
                .build();
    }

    @Override
    public String getPetAge(LocalDate dateOfBirth) {
        Period period = Period.between(dateOfBirth, LocalDate.now());
        int years = period.getYears();
        int months = period.getMonths();

        if (years > 0) {
            return years + " years" + (months > 0 ? " " + months + " months" : "");
        } else {
            return months + " months";
        }
    }

    @Override
    public NotificationDTO toDTO(Notification notification) {
        return NotificationDTO.builder()
                .notificationId(notification.getNotificationId())
                .recipientId(notification.getRecipientId())
                .entityId(notification.getEntityId())
                .type(notification.getType())
                .message(notification.getMessage())
                .status(notification.getStatus())
                .createdAt(notification.getCreatedAt())
                .initiatorId(notification.getInitiatorId())
                .build();
    }

    @Override
    public ChatDTO mapToChatDTO(Chat chat) {
        if (chat == null) {
            return null;
        }

        return ChatDTO.builder()
                .chatId(chat.getChatId())
                .user1Id(chat.getUser1().getUserId())
                .user2Id(chat.getUser2().getUserId())
                .createdAt(chat.getCreatedAt())
                .lastMessageTimestamp(chat.getLastMessageTimestamp())
                .build();
    }

    @Override
    public Chat mapToChat(ChatDTO chatDTO) {
        if (chatDTO == null) {
            return null;
        }

        User user1 = userRepository.findById(chatDTO.getUser1Id())
                .orElseThrow(() -> new UserNotFound("User1 not found"));
        User user2 = userRepository.findById(chatDTO.getUser2Id())
                .orElseThrow(() -> new UserNotFound("User2 not found"));

        return Chat.builder()
                .user1(user1)
                .user2(user2)
                .createdAt(chatDTO.getCreatedAt())
                .lastMessageTimestamp(chatDTO.getLastMessageTimestamp())
                .build();
    }

    // Friend Request conversions
    @Override
    public FriendRequestDTO mapToFriendRequestDTO(FriendRequest friendRequest) {
        if (friendRequest == null) return null;

        return FriendRequestDTO.builder()
                .requestId(friendRequest.getId())
                .sender(mapToUserDTO(friendRequest.getSender()))
                .receiver(mapToUserDTO(friendRequest.getReceiver()))
                .createdAt(friendRequest.getCreatedAt()).build();
    }
    @Override
    public UserChatDTO mapToUserChatDTO(UserChat userChat) {
        if (userChat == null)
            return null;

        return UserChatDTO.builder()
                .userChatId(userChat.getUserChatId())
                .chatId(userChat.getChat().getChatId())
                .userId(userChat.getUser().getUserId())
                .pinned(userChat.getPinned())
                .unread(userChat.getUnread())
                .muted(userChat.getMuted())

                .build();
    }

    @Override
    public FriendRequest mapToFriendRequest(FriendRequestDTO friendRequestDTO) {
        if (friendRequestDTO == null) return null;

        return FriendRequest.builder()
                .sender(getUser(friendRequestDTO.getSender().getUserId()))
                .receiver(getUser(friendRequestDTO.getReceiver().getUserId()))
                .createdAt(friendRequestDTO.getCreatedAt()).build();
    }

    public MessageDTO mapToMessageDTO(Message message) {
        if (message == null) {
            return null;
        }

        return MessageDTO.builder()
                .messageId(message.getMessageId())
                .chatId(message.getChat().getChatId())
                .senderId(message.getSender().getUserId())
                .content(message.getContent())
                .replyToMessageId(
                        Optional.ofNullable(message.getReplyTo())
                                .map(Message::getMessageId)
                                .orElse(null)
                )
                .sentAt(message.getSentAt())
                .status(message.getStatus())
                .isFile(message.isFile())
                .isEdited(message.isEdited())
                .reactions(
                        Optional.ofNullable(message.getReactions())
                                .orElseGet(Collections::emptyList)
                                .stream()
                                .map(this::mapToMessageReactionDTO)
                                .toList()
                )
                .build();
    }


    @Override
    public FriendDTO mapToFriendDTO(Friendship friendship, User user) {
        if (friendship == null) return null;

        return FriendDTO.builder()
                .friendshipId(friendship.getId())
                .friend(mapToUserDTO(user))
                .createdAt(friendship.getCreatedAt())
                .build();
    }

    @Override
    public FollowDTO mapToFollowDTO(Follow follow) {
        if (follow == null) return null;

        return FollowDTO.builder()
                .followId(follow.getId())
                .follower(mapToUserDTO(follow.getFollower()))
                .followed(mapToUserDTO(follow.getFollowed()))
                .createdAt(follow.getCreatedAt())
                .build();
    }

    @Override
    public Follow mapToFollow(FollowDTO followDTO) {
        if (followDTO == null) return null;

        return Follow.builder()
                .follower(getUser(followDTO.getFollower().getUserId()))
                .followed(getUser(followDTO.getFollowed().getUserId()))
                .createdAt(followDTO.getCreatedAt())
                .build();
    }

    @Override
    public BlockDTO mapToBlockDTO(Block block) {
        if (block == null) return null;

        return BlockDTO.builder()
                .blockId(block.getBlockId())
                .blocker(mapToUserDTO(block.getBlocker()))
                .blocked(mapToUserDTO(block.getBlocked()))
                .createdAt(block.getCreatedAt())
                .build();
    }

    @Override
    public Block mapToBlock(BlockDTO blockDTO) {
        if (blockDTO == null) return null;

        return Block.builder()
                .blocker(getUser(blockDTO.getBlocker().getUserId()))
                .blocked(getUser(blockDTO.getBlocked().getUserId()))
                .createdAt(blockDTO.getCreatedAt())
                .build();
    }

    @Override
    public UserDTO mapToUserDTO(User user) {
        if (user == null) return null;

        return UserDTO.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .email(user.getEmail())
                .build();
    }

    private User getUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFound("User not found with ID: " + userId));
    }

    public MessageReactionDTO mapToMessageReactionDTO(MessageReaction messageReaction) {
        if(messageReaction == null) return null;

        return MessageReactionDTO.builder()
                .messageReactionId(messageReaction.getMessageReactionId())
                .messageId(messageReaction.getMessage().getMessageId())
                .userId(messageReaction.getUser().getUserId())
                .reactionType(messageReaction.getReactionType())
                .build();
    }

    @Override
    public PetPostDTO mapToPetPostDTO(PetPost post) {
        return PetPostDTO.builder()
                .postId(post.getPostId())
                .ownerId(post.getOwner().getUserId())
                .petDTO(mapToPetDto(post.getPet()))
                .description(post.getDescription())
                .latitude(post.getLatitude())
                .longitude(post.getLongitude())
                .postType(post.getPostType())
                .postStatus(post.getPostStatus())
                .reactedUsersIds(
                        post.getReactedUsers()
                                .stream()
                                .map(User::getUserId)
                                .collect(Collectors.toSet())
                )
                .reacts(post.getReacts())
                .createdAt(post.getCreatedAt())
                .updatedAt(post.getUpdatedAt())
                .build();
    }
}
