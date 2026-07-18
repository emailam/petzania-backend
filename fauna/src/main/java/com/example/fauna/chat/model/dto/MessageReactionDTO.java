package com.example.fauna.chat.model.dto;

import com.example.fauna.chat.model.enums.MessageReact;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MessageReactionDTO {
    private UUID messageReactionId;
    private UUID userId;
    private UUID messageId;
    private MessageReact reactionType;
}