package com.example.registrationmodule.service;

import com.example.registrationmodule.model.dto.admin.AdminDTO;
import com.example.registrationmodule.model.dto.chat.ChatDTO;
import com.example.registrationmodule.model.dto.chat.UserChatDTO;
import com.example.registrationmodule.model.dto.friend.BlockDTO;
import com.example.registrationmodule.model.dto.friend.FollowDTO;
import com.example.registrationmodule.model.dto.friend.FriendDTO;
import com.example.registrationmodule.model.dto.friend.FriendRequestDTO;
import com.example.registrationmodule.model.dto.media.MediaDTO;
import com.example.registrationmodule.model.dto.media.MediaResponseDTO;
import com.example.registrationmodule.model.dto.message.MessageDTO;
import com.example.registrationmodule.model.dto.message.MessageReactionDTO;
import com.example.registrationmodule.model.dto.notification.NotificationDTO;
import com.example.registrationmodule.model.dto.pet.PetDTO;
import com.example.registrationmodule.model.dto.petpost.PetPostDTO;
import com.example.registrationmodule.model.dto.user.RegisterUserDTO;
import com.example.registrationmodule.model.dto.user.UpdateUserProfileDto;
import com.example.registrationmodule.model.dto.user.UserDTO;
import com.example.registrationmodule.model.dto.user.UserProfileDTO;
import com.example.registrationmodule.model.entity.adoption_and_breeding.PetPost;
import com.example.registrationmodule.model.entity.friends_and_chats.*;
import com.example.registrationmodule.model.entity.notification.Notification;
import com.example.registrationmodule.model.entity.user_management.Admin;
import com.example.registrationmodule.model.entity.user_management.Media;
import com.example.registrationmodule.model.entity.user_management.Pet;
import com.example.registrationmodule.model.entity.user_management.User;

import java.time.LocalDate;

public interface IDTOConversionService {

    UserProfileDTO mapToUserProfileDto(User user);
    NotificationDTO toDTO(Notification notification);

    User mapToUser(UpdateUserProfileDto updateUserProfileDto);
    AdminDTO mapToAdminDTO(Admin admin);

    Admin mapToAdmin(AdminDTO adminDTO);
    PetDTO mapToPetDto(Pet pet);
    Pet mapToPet(PetDTO petDTO);
    MediaResponseDTO mediaToDto(Media media);
    Media mapToMedia(MediaDTO mediaDTO);
    User mapToUser(RegisterUserDTO registerUserDTO);

    String getPetAge(LocalDate dateOfBirth);
    ChatDTO mapToChatDTO(Chat chat);

    Chat mapToChat(ChatDTO chatDTO);

    FollowDTO mapToFollowDTO(Follow follow);

    Follow mapToFollow(FollowDTO followDTO);

    BlockDTO mapToBlockDTO(Block block);

    Block mapToBlock(BlockDTO blockDTO);

    FriendRequestDTO mapToFriendRequestDTO(FriendRequest friendRequest);

    FriendRequest mapToFriendRequest(FriendRequestDTO friendRequestDTO);

    FriendDTO mapToFriendDTO(Friendship friendship, User user);

    UserDTO mapToUserDTO(User user);

    UserChatDTO mapToUserChatDTO(UserChat userChat);

    MessageDTO mapToMessageDTO(Message message);

    MessageReactionDTO mapToMessageReactionDTO(MessageReaction messageReaction);
    PetPostDTO mapToPetPostDTO(PetPost post);
}
