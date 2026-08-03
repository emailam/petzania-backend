package com.example.fauna.chat.service.contract;

import com.example.fauna.chat.model.dto.MessageDTO;
import com.example.fauna.chat.model.dto.SendMessageDTO;
import com.example.fauna.chat.model.enums.MessageReact;
import org.springframework.data.domain.Page;

import java.util.UUID;

public interface IMessageService {
    MessageDTO sendMessage(SendMessageDTO sendMessageDTO, UUID senderId);

    Page<MessageDTO> getMessagesByChat(UUID chatId, UUID userId, int page, int size);

    boolean hasUnreadMessages(UUID userId);

    void deleteMessage(UUID messageId, UUID userId);

    MessageDTO updateMessageContent(UUID messageId, UUID userId, String content);

    void markMessagesRead(UUID chatId, UUID upToMessageId, UUID userId);

    MessageDTO reactToMessage(UUID messageId, UUID userId, MessageReact reactionType);

    void removeReaction(UUID messageId, UUID userId);
}
