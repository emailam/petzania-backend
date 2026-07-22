package com.example.fauna.chat.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChatSyncDTO {
    private boolean hasNew;
    private List<ChatSyncItemDTO> chats;
    private Instant nextSince;
}
