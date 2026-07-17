package com.example.fauna.message.service;

import com.example.fauna.message.model.*;
import org.springframework.data.domain.Page;

import java.util.UUID;

public interface IMessageService {
    MessageDTO sendMessage(SendMessageDTO sendMessageDTO, UUID senderId);

    Page<MessageDTO> getMessagesByChat(UUID chatId, UUID userId, int page, int size);

    MessageDTO getMessageById(UUID messageId, UUID userId);

    void deleteMessage(UUID messageId, UUID userId);

    MessageDTO updateMessageContent(UUID messageId, UUID userId, String content);

    MessageDTO updateMessageStatus(UUID messageId, UUID userId, MessageStatus messageStatus);

    MessageReactionDTO reactToMessage(UUID messageId, UUID userId, MessageReact reactionType);

    void removeReaction(UUID messageId, UUID userId);

    long getTotalUnreadCount(UUID userId);
}
