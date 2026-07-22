package com.example.fauna.chat.service.contract;

import com.example.fauna.chat.model.dto.MessageDTO;
import com.example.fauna.chat.model.dto.MessageReactionDTO;
import com.example.fauna.chat.model.dto.MessageSyncDTO;
import com.example.fauna.chat.model.dto.SendMessageDTO;
import com.example.fauna.chat.model.enums.MessageReact;
import com.example.fauna.chat.model.enums.MessageStatus;
import org.springframework.data.domain.Page;

import java.time.Instant;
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

    Instant messageSyncFingerprint(UUID chatId, UUID userId);

    MessageSyncDTO getMessageSync(UUID chatId, UUID userId, Instant since, int limit, Instant now);
}
