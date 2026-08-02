package com.example.fauna.chat.service.impl;

import com.example.fauna.cloud.service.impl.MediaService;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.dto.MessageDTO;
import com.example.fauna.chat.service.contract.IMessageConversionService;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
@Transactional
public class MessageConversionService implements IMessageConversionService {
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
                .sentAt(message.getSentAt())
                .status(message.getStatus())
                .isFile(message.isFile())
                .isEdited(message.isEdited())
                .reaction(message.getReaction())
                .build();
    }

    private String resolveMessageContent(Message message) {
        if (message.isFile() && message.getMediaId() != null) {
            return mediaService.resolveUrl(message.getMediaId());
        }
        return message.getContent();
    }
}
