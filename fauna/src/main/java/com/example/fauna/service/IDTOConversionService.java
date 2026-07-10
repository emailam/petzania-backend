package com.example.fauna.service;

import com.example.fauna.model.dto.admin.AdminDTO;
import com.example.fauna.model.dto.config.AppConfigEntryDTO;
import com.example.fauna.model.dto.chat.ChatDTO;
import com.example.fauna.model.dto.chat.UserChatDTO;
import com.example.fauna.model.dto.friend.BlockDTO;
import com.example.fauna.model.dto.friend.FollowDTO;
import com.example.fauna.model.dto.message.MessageDTO;
import com.example.fauna.model.dto.message.MessageReactionDTO;
import com.example.fauna.model.dto.notification.NotificationDTO;
import com.example.fauna.model.dto.pet.PetDTO;
import com.example.fauna.model.dto.petpost.PetPostDTO;
import com.example.fauna.model.dto.petpost.PetPostReactionUserDTO;
import com.example.fauna.model.dto.user.RegisterUserDTO;
import com.example.fauna.model.dto.user.UserDTO;
import com.example.fauna.model.dto.user.UserCoreCache;
import com.example.fauna.model.dto.user.UserProfileDTO;
import com.example.fauna.model.entity.adoption_and_breeding.PetPost;
import com.example.fauna.model.entity.config.AppConfig;
import com.example.fauna.model.entity.friends_and_chats.*;
import com.example.fauna.model.entity.notification.Notification;
import com.example.fauna.model.entity.user_management.Admin;
import com.example.fauna.model.entity.user_management.Pet;
import com.example.fauna.model.entity.user_management.User;

import java.time.LocalDate;

public interface IDTOConversionService {

    UserProfileDTO mapToUserProfileDto(User user);

    UserProfileDTO mapToUserProfileDto(UserCoreCache core);

    NotificationDTO toDTO(Notification notification);

    AdminDTO mapToAdminDTO(Admin admin);

    Admin mapToAdmin(AdminDTO adminDTO);

    PetDTO mapToPetDto(Pet pet);

    Pet mapToPet(PetDTO petDTO);

    User mapToUser(RegisterUserDTO registerUserDTO);

    String getPetAge(LocalDate dateOfBirth);

    ChatDTO mapToChatDTO(Chat chat);

    FollowDTO mapToFollowDTO(Follow follow);

    BlockDTO mapToBlockDTO(Block block);

    UserDTO mapToUserDTO(User user);

    UserChatDTO mapToUserChatDTO(UserChat userChat);

    MessageDTO mapToMessageDTO(Message message);

    MessageReactionDTO mapToMessageReactionDTO(MessageReaction messageReaction);

    PetPostDTO mapToPetPostDTO(PetPost post, boolean reactedByMe);

    PetPostReactionUserDTO mapToPetPostReactionUserDTO(User user, boolean isFollowing);

    AppConfigEntryDTO mapToAppConfigEntryDTO(AppConfig config);
}
