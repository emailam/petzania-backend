package com.example.fauna.chat.service.impl;

import com.example.fauna.cloud.service.impl.MediaService;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.dto.MessageDTO;
import com.example.fauna.chat.model.entity.MessageReaction;
import com.example.fauna.chat.model.dto.MessageReactionDTO;
import com.example.fauna.chat.repository.MessageReactionRepository;
import com.example.fauna.chat.service.contract.IMessageConversionService;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
@Transactional
public class MessageConversionService implements IMessageConversionService {
    private final MessageReactionRepository messageReactionRepository;
    private final MediaService mediaService;


    public MessageDTO mapToMessageDTO(Message message) {
        if (message == null) {
            return null;
        }

        return MessageDTO.builder()
                .messageId(message.getMessageId())
                .chatId(message.getChatId())
                .senderId(message.getSenderId())
                .clientMessageId(message.getClientMessageId())
                .content(resolveMessageContent(message))
                .replyToMessageId(message.getReplyToId())
                .sentAt(message.getSentAt())
                .status(message.getStatus())
                .isFile(message.isFile())
                .isEdited(message.isEdited())
                .deleted(message.getDeletedAt() != null)
                .reaction(messageReactionRepository.findByMessageId(message.getMessageId())
                        .map(this::mapToMessageReactionDTO)
                        .orElse(null))
                .build();
    }

    @Override
    public MessageReactionDTO mapToMessageReactionDTO(MessageReaction messageReaction) {
        if(messageReaction == null) return null;

        return MessageReactionDTO.builder()
                .messageReactionId(messageReaction.getMessageReactionId())
                .messageId(messageReaction.getMessageId())
                .userId(messageReaction.getUserId())
                .reactionType(messageReaction.getReactionType())
                .build();
    }

    private String resolveMessageContent(Message message) {
        if (message.isFile() && message.getMediaId() != null) {
            return mediaService.resolveUrl(message.getMediaId());
        }
        return message.getContent();
    }
}
