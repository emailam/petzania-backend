package com.example.fauna.service._impl;

import com.example.fauna.exception.pet.PetNotFound;
import com.example.fauna.exception.user.UserNotFound;
import com.example.fauna.model.dto.admin.AdminDTO;
import com.example.fauna.model.dto.config.AppConfigEntryDTO;
import com.example.fauna.model.dto.notification.NotificationDTO;
import com.example.fauna.model.dto.pet.PetDTO;
import com.example.fauna.model.dto.petpost.PetPostDTO;
import com.example.fauna.model.dto.petpost.PetPostReactionUserDTO;
import com.example.fauna.model.dto.user.RegisterUserDTO;
import com.example.fauna.model.dto.user.UserCoreCache;
import com.example.fauna.model.dto.user.UserProfileDTO;
import com.example.fauna.model.dto.chat.ChatDTO;
import com.example.fauna.model.dto.friend.BlockDTO;
import com.example.fauna.model.dto.friend.FollowDTO;
import com.example.fauna.model.dto.message.MessageDTO;
import com.example.fauna.model.dto.chat.UserChatDTO;
import com.example.fauna.model.dto.message.MessageReactionDTO;
import com.example.fauna.model.dto.user.UserDTO;
import com.example.fauna.model.entity.adoption_and_breeding.PetPost;
import com.example.fauna.model.entity.config.AppConfig;
import com.example.fauna.model.entity.friends_and_chats.*;
import com.example.fauna.model.entity.notification.Notification;
import com.example.fauna.model.entity.user_management.Admin;
import com.example.fauna.model.entity.user_management.Pet;
import com.example.fauna.model.entity.user_management.User;

import com.example.fauna.repository.friends_and_chats.MessageReactionRepository;
import com.example.fauna.repository.user_management.PetRepository;
import com.example.fauna.repository.user_management.UserRepository;
import com.example.fauna.service.IDTOConversionService;
import com.example.fauna.service._impl.user_management.MediaService;
import com.example.fauna.service.user_management.IPresenceService;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@AllArgsConstructor
@Transactional
public class DTOConversionService implements IDTOConversionService {

    private final UserRepository userRepository;
    private final PetRepository petRepository;
    private final MessageReactionRepository messageReactionRepository;
    private final IPresenceService presenceService;
    private final MediaService mediaService;

    private String resolveUrl(UUID mediaId) {
        if (mediaId == null) {
            return null;
        }
        List<String> urls = mediaService.resolveUrls(List.of(mediaId));
        return urls.isEmpty() ? null : urls.getFirst();
    }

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
                user.getBio(),
                resolveUrl(user.getProfilePictureMediaId()),
                petRepository.findByUserId(user.getUserId()).stream().map(this::mapToPetDto).collect(Collectors.toList()),
                user.isBlocked(),
                presenceService.isOnline(user.getUserId())
        );
    }

    @Override
    public UserProfileDTO mapToUserProfileDto(UserCoreCache core) {
        if (core == null) {
            return null;
        }
        return new UserProfileDTO(
                core.getUserId(),
                core.getUsername(),
                core.getEmail(),
                core.getName(),
                core.getBio(),
                resolveUrl(core.getProfilePictureMediaId()),
                petRepository.findByUserId(core.getUserId()).stream().map(this::mapToPetDto).toList(),
                core.isBlocked(),
                presenceService.isOnline(core.getUserId())
        );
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
        return PetDTO.builder()
                .petId(pet.getPetId())
                .name(pet.getName())
                .description(pet.getDescription())
                .gender(pet.getGender())
                .dateOfBirth(pet.getDateOfBirth())
                .age(getPetAge(pet.getDateOfBirth()))
                .breed(pet.getBreed())
                .species(pet.getSpecies())
                .myVaccinesURLs(mediaService.resolveUrls(pet.getMyVaccinesMediaIds()))
                .myPicturesURLs(mediaService.resolveUrls(pet.getMyPicturesMediaIds()))
                .userId(pet.getUserId())
                .build();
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
        pet.setMyVaccinesMediaIds(petDto.getMyVaccinesMediaIds());
        pet.setMyPicturesMediaIds(petDto.getMyPicturesMediaIds());

        if (!userRepository.existsById(petDto.getUserId())) {
            throw new UserNotFound("User not found");
        }
        pet.setUserId(petDto.getUserId());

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
                .user1Id(chat.getUser1Id())
                .user2Id(chat.getUser2Id())
                .createdAt(chat.getCreatedAt())
                .lastMessageTimestamp(chat.getLastMessageTimestamp())
                .build();
    }

    @Override
    public UserChatDTO mapToUserChatDTO(UserChat userChat) {
        if (userChat == null)
            return null;

        return UserChatDTO.builder()
                .userChatId(userChat.getUserChatId())
                .chatId(userChat.getChatId())
                .userId(userChat.getUserId())
                .pinned(userChat.getPinned())
                .unread(userChat.getUnread())
                .muted(userChat.getMuted())

                .build();
    }

    public MessageDTO mapToMessageDTO(Message message) {
        if (message == null) {
            return null;
        }

        return MessageDTO.builder()
                .messageId(message.getMessageId())
                .chatId(message.getChatId())
                .senderId(message.getSenderId())
                .content(resolveMessageContent(message))
                .replyToMessageId(message.getReplyToId())
                .sentAt(message.getSentAt())
                .status(message.getStatus())
                .isFile(message.isFile())
                .isEdited(message.isEdited())
                .reaction(messageReactionRepository.findByMessageId(message.getMessageId())
                        .map(this::mapToMessageReactionDTO)
                        .orElse(null))
                .build();
    }


    @Override
    public FollowDTO mapToFollowDTO(Follow follow) {
        if (follow == null) return null;

        return FollowDTO.builder()
                .followId(follow.getId())
                .follower(mapToUserDTO(getUser(follow.getFollowerId())))
                .followed(mapToUserDTO(getUser(follow.getFollowedId())))
                .createdAt(follow.getCreatedAt())
                .build();
    }

    @Override
    public BlockDTO mapToBlockDTO(Block block) {
        if (block == null) return null;

        return BlockDTO.builder()
                .blockId(block.getBlockId())
                .blocker(mapToUserDTO(getUser(block.getBlockerId())))
                .blocked(mapToUserDTO(getUser(block.getBlockedId())))
                .createdAt(block.getCreatedAt())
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

    private String resolveMessageContent(Message message) {
        if (message.isFile() && message.getMediaId() != null) {
            return resolveUrl(message.getMediaId());
        }
        return message.getContent();
    }

    public MessageReactionDTO mapToMessageReactionDTO(MessageReaction messageReaction) {
        if(messageReaction == null) return null;

        return MessageReactionDTO.builder()
                .messageReactionId(messageReaction.getMessageReactionId())
                .messageId(messageReaction.getMessageId())
                .userId(messageReaction.getUserId())
                .reactionType(messageReaction.getReactionType())
                .build();
    }

    @Override
    public PetPostDTO mapToPetPostDTO(PetPost post, boolean reactedByMe) {
        Pet pet = petRepository.findById(post.getPetId())
                .orElseThrow(() -> new PetNotFound("Pet not found with ID: " + post.getPetId()));
        return PetPostDTO.builder()
                .postId(post.getPostId())
                .ownerId(post.getOwnerId())
                .petDTO(mapToPetDto(pet))
                .description(post.getDescription())
                .latitude(post.getLatitude())
                .longitude(post.getLongitude())
                .postStatus(post.getPostStatus())
                .reactedByMe(reactedByMe)
                .reacts(post.getReacts())
                .createdAt(post.getCreatedAt())
                .updatedAt(post.getUpdatedAt())
                .build();
    }

    @Override
    public PetPostReactionUserDTO mapToPetPostReactionUserDTO(User user, boolean isFollowing) {
        if (user == null) {
            return null;
        }
        return PetPostReactionUserDTO.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .profilePictureURL(resolveUrl(user.getProfilePictureMediaId()))
                .isFollowing(isFollowing)
                .build();
    }

    @Override
    public AppConfigEntryDTO mapToAppConfigEntryDTO(AppConfig config) {
        if (config == null) {
            return null;
        }

        return new AppConfigEntryDTO(
                config.getConfigKey(),
                config.getConfigValue(),
                config.getUpdatedAt(),
                config.getUpdatedBy()
        );
    }
}
