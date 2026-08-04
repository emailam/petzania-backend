package com.example.fauna.chat.service.impl;

import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna._common.service.contract.IPresenceService;
import com.example.fauna.chat.model.dto.ChatDTO;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.exception.ChatNotFound;
import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.chat.service.contract.IChatConversionService;
import com.example.fauna.chat.service.contract.IChatService;
import com.example.fauna.cloud.service.impl.MediaService;
import com.example.fauna.social.util.BlockGuard;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.user.repository.UserRepository;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@AllArgsConstructor
@Transactional
@Slf4j
public class ChatService implements IChatService {
    private final ChatRepository chatRepository;
    private final MessageRepository messageRepository;
    private final BlockGuard blockGuard;
    private final UserRepository userRepository;
    private final IChatConversionService chatConversionService;
    private final MediaService mediaService;
    private final IPresenceService presenceService;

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

        blockGuard.assertNotBlocked(user1Id, user2Id);

        Chat chat = chatRepository.findByUsers(user1Id, user2Id).orElse(null);
        if (chat == null) {
            Instant now = Instant.now();
            chatRepository.insertIfAbsent(UUID.randomUUID(), user1Id, user2Id, now);
            chat = chatRepository.findByUsers(user1Id, user2Id)
                    .orElseThrow(() -> new ChatNotFound("Chat could not be created"));
        }

        return enrichChats(List.of(chat), user1Id).getFirst();
    }

    @Override
    public List<ChatDTO> getChatsForUser(UUID userId) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFound("User not found with id: " + userId);
        }

        return enrichChats(chatRepository.findAllByParticipant(userId), userId);
    }

    @Override
    public ChatDTO getChatById(UUID chatId, UUID userId) {
        Chat chat = requireParticipant(chatId, userId);
        return enrichChats(List.of(chat), userId).getFirst();
    }

    @Override
    public void deleteChatById(UUID chatId, UUID userId) {
        Chat chat = requireParticipant(chatId, userId);
        Instant now = Instant.now();

        messageRepository.softDeleteByChatId(chatId, now);
        chatRepository.delete(chat);
    }

    private Chat requireParticipant(UUID chatId, UUID userId) {
        Chat chat = chatRepository.findById(chatId)
                .orElseThrow(() -> new ChatNotFound("Chat does not exist"));
        if (!chat.getUser1Id().equals(userId) && !chat.getUser2Id().equals(userId)) {
            throw new UserAccessDenied("You can only access your chats");
        }

        return chat;
    }

    private List<ChatDTO> enrichChats(List<Chat> chats, UUID currentUserId) {
        if (chats.isEmpty()) {
            return List.of();
        }

        Set<UUID> otherUserIds = chats.stream()
                .map(chat -> getOtherParticipantId(chat, currentUserId))
                .collect(Collectors.toSet());

        Map<UUID, User> usersById = userRepository.findAllById(otherUserIds).stream()
                .collect(Collectors.toMap(User::getUserId, Function.identity()));

        if (usersById.size() != otherUserIds.size()) {
            throw new UserNotFound("A chat participant no longer exists");
        }

        Set<UUID> chatIds = chats.stream()
                .map(Chat::getChatId)
                .collect(Collectors.toSet());

        Map<UUID, Message> latestMessagesByChatId = messageRepository
                .findLatestMessagesForChats(chatIds)
                .stream()
                .collect(Collectors.toMap(Message::getChatId, Function.identity()));

        Set<UUID> profileMediaIds = usersById.values().stream()
                .map(User::getProfilePictureMediaId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<UUID, String> imageUrlsByMediaId = mediaService.resolveUrlMap(profileMediaIds);
        
        Map<UUID, Boolean> onlineByUserId = otherUserIds.stream()
                .collect(Collectors.toMap(Function.identity(), presenceService::isOnline));

        return chats.stream()
                .map(chat -> {
                    UUID otherUserId = getOtherParticipantId(chat, currentUserId);
                    User otherUser = usersById.get(otherUserId);
                    UUID profileMediaId = otherUser.getProfilePictureMediaId();
                    return chatConversionService.mapToChatDTO(
                            chat,
                            currentUserId,
                            otherUser,
                            latestMessagesByChatId.get(chat.getChatId()),
                            profileMediaId != null ? imageUrlsByMediaId.get(profileMediaId) : null,
                            onlineByUserId.get(otherUserId)
                    );
                })
                .toList();
    }

    private UUID getOtherParticipantId(Chat chat, UUID userId) {
        if (chat.getUser1Id().equals(userId)) {
            return chat.getUser2Id();
        }
        if (chat.getUser2Id().equals(userId)) {
            return chat.getUser1Id();
        }
        throw new UserAccessDenied("You can only access your chats");
    }
}
