package com.example.fauna.chat.service.impl;

import com.example.fauna.chat.model.dto.ChatDTO;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.enums.MessageStatus;
import com.example.fauna.user.model.entity.User;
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
        UUID currentUserId = UUID.randomUUID();
        UUID otherUserId = UUID.randomUUID();
        Instant sentAt = Instant.now();

        Chat chat = Chat.builder()
                .chatId(chatId)
                .user1Id(currentUserId)
                .user2Id(otherUserId)
                .build();
        User otherUser = User.builder()
                .userId(otherUserId)
                .username("sara")
                .name("Sara Ahmed")
                .build();
        Message lastMessage = Message.builder()
                .chatId(chatId)
                .senderId(currentUserId)
                .content("See you at the park")
                .sentAt(sentAt)
                .status(MessageStatus.READ)
                .isFile(true)
                .build();

        ChatDTO dto = chatConversionService.mapToChatDTO(
                chat,
                currentUserId,
                otherUser,
                lastMessage,
                "https://cdn.example.com/sara.jpg",
                true
        );

        assertEquals(chatId, dto.getChatId());
        assertEquals(otherUserId, dto.getOtherUserId());
        assertEquals("Sara Ahmed", dto.getOtherUserName());
        assertEquals("https://cdn.example.com/sara.jpg", dto.getOtherUserImageUrl());
        assertEquals(true, dto.isOtherUserOnline());
        assertEquals("See you at the park", dto.getLastMessageContent());
        assertEquals(sentAt, dto.getLastMessageTimestamp());
        assertEquals(MessageStatus.READ, dto.getLastMessageStatus());
        assertEquals(true, dto.isLastMessageFromCurrentUser());
        assertEquals(true, dto.isLastMessageFile());
    }

    @Test
    void mapToChatDTO_usesUsernameAndNullMessageFieldsForEmptyChat() {
        UUID currentUserId = UUID.randomUUID();
        User otherUser = User.builder()
                .userId(UUID.randomUUID())
                .username("sara")
                .name(" ")
                .build();

        ChatDTO dto = chatConversionService.mapToChatDTO(
                Chat.builder().chatId(UUID.randomUUID()).build(),
                currentUserId,
                otherUser,
                null,
                null,
                false
        );

        assertEquals("sara", dto.getOtherUserName());
        assertNull(dto.getOtherUserImageUrl());
        assertNull(dto.getLastMessageContent());
        assertNull(dto.getLastMessageTimestamp());
        assertNull(dto.getLastMessageStatus());
        assertEquals(false, dto.isLastMessageFromCurrentUser());
        assertEquals(false, dto.isLastMessageFile());
    }

    @Test
    void mapToChatDTO_returnsNullWhenChatNull() {
        assertNull(chatConversionService.mapToChatDTO(
                null, UUID.randomUUID(), null, null, null, false));
    }

}
