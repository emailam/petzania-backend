package com.example.fauna.model.dto.message;

import com.example.fauna.model.enumeration.MessageReact;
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