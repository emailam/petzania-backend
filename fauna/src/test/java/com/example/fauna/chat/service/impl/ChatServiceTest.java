package com.example.fauna.chat.service.impl;

import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna.chat.model.dto.ChatDTO;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.exception.ChatNotFound;
import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.chat.service.contract.IChatConversionService;
import com.example.fauna.social.model.exception.SocialBlockingExist;
import com.example.fauna.social.util.BlockGuard;
import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatServiceTest {

    @Mock private ChatRepository chatRepository;
    @Mock private MessageRepository messageRepository;
    @Mock private BlockGuard blockGuard;
    @Mock private UserRepository userRepository;
    @Mock private IChatConversionService chatConversionService;

    private ChatService chatService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        chatService = new ChatService(
                chatRepository,
                messageRepository,
                blockGuard,
                userRepository,
                chatConversionService
        );
    }

    @Test
    void createChatIfNotExists_createsChat() {
        UUID user1Id = UUID.randomUUID();
        UUID user2Id = UUID.randomUUID();
        Chat chat = Chat.builder().chatId(UUID.randomUUID()).user1Id(user1Id).user2Id(user2Id).build();
        ChatDTO chatDTO = new ChatDTO();

        when(userRepository.existsById(user1Id)).thenReturn(true);
        when(userRepository.existsById(user2Id)).thenReturn(true);
        when(chatRepository.findByUsers(user1Id, user2Id))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(chat));
        when(chatConversionService.mapToChatDTO(chat)).thenReturn(chatDTO);

        ChatDTO result = chatService.createChatIfNotExists(user1Id, user2Id);

        assertNotNull(result);
        verify(chatRepository).insertIfAbsent(any(UUID.class), eq(user1Id), eq(user2Id), any(Instant.class));
    }

    @Test
    void createChatIfNotExists_returnsExistingChat() {
        UUID user1Id = UUID.randomUUID();
        UUID user2Id = UUID.randomUUID();
        Chat chat = Chat.builder().chatId(UUID.randomUUID()).user1Id(user2Id).user2Id(user1Id).build();
        ChatDTO chatDTO = new ChatDTO();

        when(userRepository.existsById(user1Id)).thenReturn(true);
        when(userRepository.existsById(user2Id)).thenReturn(true);
        when(chatRepository.findByUsers(user1Id, user2Id)).thenReturn(Optional.of(chat));
        when(chatConversionService.mapToChatDTO(chat)).thenReturn(chatDTO);

        assertNotNull(chatService.createChatIfNotExists(user1Id, user2Id));
        verify(chatRepository, never()).insertIfAbsent(any(), any(), any(), any());
    }

    @Test
    void createChatIfNotExists_selfChat_throws() {
        UUID userId = UUID.randomUUID();

        assertThrows(IllegalArgumentException.class,
                () -> chatService.createChatIfNotExists(userId, userId));
    }

    @Test
    void createChatIfNotExists_userNotFound_throws() {
        UUID user1Id = UUID.randomUUID();
        UUID user2Id = UUID.randomUUID();
        when(userRepository.existsById(user1Id)).thenReturn(false);

        assertThrows(UserNotFound.class,
                () -> chatService.createChatIfNotExists(user1Id, user2Id));
    }

    @Test
    void createChatIfNotExists_blocked_throws() {
        UUID user1Id = UUID.randomUUID();
        UUID user2Id = UUID.randomUUID();
        when(userRepository.existsById(user1Id)).thenReturn(true);
        when(userRepository.existsById(user2Id)).thenReturn(true);
        doThrow(new SocialBlockingExist("blocked"))
                .when(blockGuard).assertNotBlocked(user1Id, user2Id);

        assertThrows(SocialBlockingExist.class,
                () -> chatService.createChatIfNotExists(user1Id, user2Id));
    }

    @Test
    void getChatsForUser_returnsParticipantChats() {
        UUID userId = UUID.randomUUID();
        Chat first = Chat.builder().chatId(UUID.randomUUID()).build();
        Chat second = Chat.builder().chatId(UUID.randomUUID()).build();
        ChatDTO firstDTO = ChatDTO.builder().chatId(first.getChatId()).build();
        ChatDTO secondDTO = ChatDTO.builder().chatId(second.getChatId()).build();

        when(userRepository.existsById(userId)).thenReturn(true);
        when(chatRepository.findAllByParticipant(userId)).thenReturn(List.of(first, second));
        when(chatConversionService.mapToChatDTO(first)).thenReturn(firstDTO);
        when(chatConversionService.mapToChatDTO(second)).thenReturn(secondDTO);

        assertEquals(List.of(firstDTO, secondDTO), chatService.getChatsForUser(userId));
    }

    @Test
    void getChatsForUser_unknownUser_throws() {
        UUID userId = UUID.randomUUID();
        when(userRepository.existsById(userId)).thenReturn(false);

        assertThrows(UserNotFound.class, () -> chatService.getChatsForUser(userId));
    }

    @Test
    void getChatById_allowsEitherParticipant() {
        UUID chatId = UUID.randomUUID();
        UUID user1Id = UUID.randomUUID();
        UUID user2Id = UUID.randomUUID();
        Chat chat = Chat.builder().chatId(chatId).user1Id(user1Id).user2Id(user2Id).build();
        ChatDTO dto = new ChatDTO();
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        when(chatConversionService.mapToChatDTO(chat)).thenReturn(dto);

        assertNotNull(chatService.getChatById(chatId, user1Id));
        assertNotNull(chatService.getChatById(chatId, user2Id));
    }

    @Test
    void getChatById_notFound_throws() {
        UUID chatId = UUID.randomUUID();
        when(chatRepository.findById(chatId)).thenReturn(Optional.empty());

        assertThrows(ChatNotFound.class,
                () -> chatService.getChatById(chatId, UUID.randomUUID()));
    }

    @Test
    void getChatById_nonParticipant_throws() {
        UUID chatId = UUID.randomUUID();
        Chat chat = Chat.builder()
                .chatId(chatId)
                .user1Id(UUID.randomUUID())
                .user2Id(UUID.randomUUID())
                .build();
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

        assertThrows(UserAccessDenied.class,
                () -> chatService.getChatById(chatId, UUID.randomUUID()));
    }

    @Test
    void deleteChatById_softDeletesChildrenThenSharedChat() {
        UUID chatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Chat chat = Chat.builder()
                .chatId(chatId)
                .user1Id(userId)
                .user2Id(UUID.randomUUID())
                .build();
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

        chatService.deleteChatById(chatId, userId);

        InOrder deletionOrder = inOrder(messageRepository, chatRepository);
        deletionOrder.verify(messageRepository).softDeleteByChatId(eq(chatId), any(Instant.class));
        deletionOrder.verify(chatRepository).delete(chat);
    }

    @Test
    void deleteChatById_notFound_throws() {
        UUID chatId = UUID.randomUUID();
        when(chatRepository.findById(chatId)).thenReturn(Optional.empty());

        assertThrows(ChatNotFound.class,
                () -> chatService.deleteChatById(chatId, UUID.randomUUID()));
    }

    @Test
    void deleteChatById_nonParticipant_throwsWithoutDeleting() {
        UUID chatId = UUID.randomUUID();
        Chat chat = Chat.builder()
                .chatId(chatId)
                .user1Id(UUID.randomUUID())
                .user2Id(UUID.randomUUID())
                .build();
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

        assertThrows(UserAccessDenied.class,
                () -> chatService.deleteChatById(chatId, UUID.randomUUID()));
        verify(chatRepository, never()).delete(any());
        verify(messageRepository, never()).softDeleteByChatId(any(), any());
    }
}
