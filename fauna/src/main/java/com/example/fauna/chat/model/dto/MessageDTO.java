package com.example.fauna.chat.model.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.example.fauna.chat.model.enums.MessageReact;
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
    private Instant sentAt;
    private MessageStatus status;
    @JsonProperty("isFile")
    private boolean isFile;
    private boolean isEdited;
    private MessageReact reaction;
}
