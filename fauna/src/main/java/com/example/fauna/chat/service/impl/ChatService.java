package com.example.fauna.chat.service.impl;

import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.chat.model.dto.UpdateUserChatDTO;
import com.example.fauna.chat.model.dto.UserChatDTO;
import com.example.fauna.chat.repository.UserChatRepository;
import com.example.fauna.chat.model.dto.ChatDTO;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.UserChat;
import com.example.fauna.chat.model.exception.ChatNotFound;
import com.example.fauna.chat.model.exception.UserChatNotFound;
import com.example.fauna.chat.service.contract.IChatConversionService;
import com.example.fauna.chat.service.contract.IChatService;
import com.example.fauna._common.model.exception.ForbiddenOperation;
import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.chat.model.dto.UnreadCountUpdateDTO;
import com.example.fauna.social.repository.BlockRepository;
import com.example.fauna.user.repository.UserRepository;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@AllArgsConstructor
@Transactional
@Slf4j
public class ChatService implements IChatService {
    private final ChatRepository chatRepository;
    private final UserChatRepository userChatRepository;
    private final BlockRepository blockRepository;
    private final UserRepository userRepository;
    private final IChatConversionService chatConversionService;
    private final SimpMessagingTemplate messagingTemplate;

    @Override
    public ChatDTO createChatIfNotExists(UUID user1Id, UUID user2Id) {
        if (user1Id.equals(user2Id)) {
            throw new IllegalArgumentException("Cannot create a chat with yourself");
        }

        if (!userRepository.existsById(user1Id)) {
            throw new UserNotFound("User 1 not found");
        }
        if (!userRepository.existsById(user2Id)) {
            throw new UserNotFound("User 2 not found");
        }

        if (blockRepository.existsByBlockerIdAndBlockedId(user1Id, user2Id)
                || blockRepository.existsByBlockerIdAndBlockedId(user2Id, user1Id)) {
            throw new ForbiddenOperation("Operation Cannot be performed due to an existing block relationship");
        }

        Chat chat = chatRepository.findByUsers(user1Id, user2Id).orElseGet(() -> {
            try {
                return chatRepository.save(
                        Chat.builder()
                                .user1Id(user1Id)
                                .user2Id(user2Id)
                                .build()
                );
            } catch (DataIntegrityViolationException ex) {
                return chatRepository.findByUsers(user1Id, user2Id)
                        .orElseThrow(() -> ex);
            }
        });

        for (UUID participantId : List.of(user1Id, user2Id)) {
            if (!userChatRepository.existsByChatIdAndUserId(chat.getChatId(), participantId)) {
                userChatRepository.save(UserChat.builder()
                        .chatId(chat.getChatId())
                        .userId(participantId)
                        .pinned(false)
                        .unread(0)
                        .muted(false)
                        .build());
            }
        }

        return chatConversionService.mapToChatDTO(chat);
    }

    @Override
    public List<ChatDTO> getChatsForUser(UUID userId) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFound("User not found with id: " + userId);
        }

        return userChatRepository.findByUserId(userId)
                .stream()
                .map(uc -> chatRepository.findById(uc.getChatId())
                        .map(chatConversionService::mapToChatDTO)
                        .orElse(null))
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toList());
    }

    @Override
    public UserChatDTO partialUpdateUserChat(UUID chatId, UUID userId, UpdateUserChatDTO updateUserChatDTO) {
        return userChatRepository.findByChatIdAndUserId(chatId, userId).map(existingUserChat -> {
            Optional.ofNullable(updateUserChatDTO.getPinned()).ifPresent(existingUserChat::setPinned);
            Optional.ofNullable(updateUserChatDTO.getMuted()).ifPresent(existingUserChat::setMuted);

            UserChat updatedUserChat = userChatRepository.save(existingUserChat);
            return chatConversionService.mapToUserChatDTO(updatedUserChat);
        }).orElseThrow(() -> new UserChatNotFound("User chat does not exist"));
    }

    @Override
    public void deleteUserChatById(UUID userChatId, UUID userId) {
        UserChat userChat = userChatRepository.findById(userChatId)
                .orElseThrow(() -> new UserChatNotFound("User chat does not exist"));
        if (!userChat.getUserId().equals(userId)) {
            throw new UserAccessDenied("You can only delete your chats");
        }
        int unreadCount = userChat.getUnread();

        userChatRepository.deleteById(userChatId);
        if (unreadCount > 0) {
            long totalUnread = userChatRepository.getTotalUnreadCount(userId);

            UnreadCountUpdateDTO unreadCountUpdateDTO = new UnreadCountUpdateDTO();
            unreadCountUpdateDTO.setTotalUnreadCount(totalUnread);
            unreadCountUpdateDTO.setUserChatUnreadCount(0);
            unreadCountUpdateDTO.setUserChatId(userChatId);

            messagingTemplate.convertAndSend(
                    "/topic/" + userId + "/unread-count",
                    unreadCountUpdateDTO
            );
        }
    }

    @Override
    public ChatDTO getChatById(UUID chatId, UUID userId) {
        Chat chat = chatRepository.findById(chatId)
                .orElseThrow(() -> new ChatNotFound("Chat does not exist"));
        if (!chat.getUser1Id().equals(userId) &&
                !chat.getUser2Id().equals(userId)) {
            throw new UserAccessDenied("You can only get your chats");
        }

        return chatConversionService.mapToChatDTO(chat);
    }

    @Override
    public UserChatDTO getUserChatById(UUID chatId, UUID userId) {
        UserChat userChat = userChatRepository
                .findByChatIdAndUserId(chatId, userId)
                .orElseThrow(() -> new UserChatNotFound(
                        String.format("UserChat not found for chatId=%s and userId=%s", chatId, userId)
                ));

        return chatConversionService.mapToUserChatDTO(userChat);
    }
}