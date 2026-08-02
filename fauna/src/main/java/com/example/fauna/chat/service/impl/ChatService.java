package com.example.fauna.chat.service.impl;

import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.chat.model.dto.ChatDTO;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.exception.ChatNotFound;
import com.example.fauna.chat.service.contract.IChatConversionService;
import com.example.fauna.chat.service.contract.IChatService;
import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.social.util.BlockGuard;
import com.example.fauna.user.repository.UserRepository;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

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

        return chatConversionService.mapToChatDTO(chat);
    }

    @Override
    public List<ChatDTO> getChatsForUser(UUID userId) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFound("User not found with id: " + userId);
        }

        return chatRepository.findAllByParticipant(userId).stream()
                .map(chatConversionService::mapToChatDTO)
                .toList();
    }

    @Override
    public ChatDTO getChatById(UUID chatId, UUID userId) {
        Chat chat = requireParticipant(chatId, userId);
        return chatConversionService.mapToChatDTO(chat);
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
}
