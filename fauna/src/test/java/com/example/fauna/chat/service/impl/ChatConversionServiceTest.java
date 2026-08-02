package com.example.fauna.chat.service.impl;

import com.example.fauna.chat.model.dto.ChatDTO;
import com.example.fauna.chat.model.entity.Chat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ChatConversionServiceTest {

    private ChatConversionService chatConversionService;

    @BeforeEach
    void setUp() {
        chatConversionService = new ChatConversionService();
    }

    @Test
    void mapToChatDTO_mapsAllFields() {
        UUID chatId = UUID.randomUUID();
        UUID user1Id = UUID.randomUUID();
        UUID user2Id = UUID.randomUUID();
        Instant createdAt = Instant.now().minusSeconds(60);
        Instant lastMessageTimestamp = Instant.now();

        Chat chat = Chat.builder()
                .chatId(chatId)
                .user1Id(user1Id)
                .user2Id(user2Id)
                .createdAt(createdAt)
                .lastMessageTimestamp(lastMessageTimestamp)
                .build();

        ChatDTO dto = chatConversionService.mapToChatDTO(chat);

        assertEquals(chatId, dto.getChatId());
        assertEquals(user1Id, dto.getUser1Id());
        assertEquals(user2Id, dto.getUser2Id());
        assertEquals(createdAt, dto.getCreatedAt());
        assertEquals(lastMessageTimestamp, dto.getLastMessageTimestamp());
    }

    @Test
    void mapToChatDTO_returnsNullWhenChatNull() {
        assertNull(chatConversionService.mapToChatDTO(null));
    }

}
