package com.example.fauna.chat.model.dto;

import com.example.fauna.chat.model.enums.MessageStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MessageDTO {
    private UUID messageId;
    private UUID chatId;
    private UUID senderId;
    private UUID clientMessageId;
    private String content;
    private UUID replyToMessageId;
    private Instant sentAt;
    private MessageStatus status;
    private boolean isFile;
    private boolean isEdited;
    private boolean deleted;
    private MessageReactionDTO reaction;
}