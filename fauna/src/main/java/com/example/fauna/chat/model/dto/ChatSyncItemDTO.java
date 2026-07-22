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
public class ChatSyncItemDTO {
    private UUID chatId;
    private UUID userChatId;
    private boolean hasNew;
    private Instant updatedAt;
    private LastMessage lastMessage;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class LastMessage {
        private UUID messageId;
        private UUID senderId;
        private String content;
        private Instant sentAt;
        private MessageStatus status;
        private boolean isFile;
    }
}
