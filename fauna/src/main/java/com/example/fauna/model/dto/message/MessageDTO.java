package com.example.fauna.model.dto.message;

import com.example.fauna.model.enumeration.MessageStatus;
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
    private String content;
    private UUID replyToMessageId;
    private Instant sentAt;
    private MessageStatus status;
    private boolean isFile;
    private boolean isEdited;
    private MessageReactionDTO reaction;
}