package com.example.fauna.message.service;

import com.example.fauna.cloud.service.impl.MediaService;
import com.example.fauna.message.model.Message;
import com.example.fauna.message.model.MessageDTO;
import com.example.fauna.message.model.MessageReaction;
import com.example.fauna.message.model.MessageReactionDTO;
import com.example.fauna.message.repository.MessageReactionRepository;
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
