package com.example.fauna.model.dto.chat;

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
public class ChatDTO {

    private UUID chatId;
    private UUID user1Id;
    private UUID user2Id;
    private Instant createdAt;
    private Instant lastMessageTimestamp;
}
