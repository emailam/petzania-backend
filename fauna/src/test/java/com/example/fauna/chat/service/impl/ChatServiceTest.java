package com.example.fauna.chat.service.impl;

import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna._common.service.contract.IPresenceService;
import com.example.fauna.chat.model.dto.ChatDTO;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.enums.MessageStatus;
import com.example.fauna.chat.model.exception.ChatNotFound;
import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.cloud.service.impl.MediaService;
import com.example.fauna.social.model.exception.SocialBlockingExist;
import com.example.fauna.social.util.BlockGuard;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
    @Mock private MediaService mediaService;
    @Mock private IPresenceService presenceService;

    private ChatService chatService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        chatService = new ChatService(
                chatRepository,
                messageRepository,
                blockGuard,
                userRepository,
                new ChatConversionService(),
                mediaService,
                presenceService
        );
    }

    @Test
    void createChatIfNotExists_createsChat() {
        UUID user1Id = UUID.randomUUID();
        UUID user2Id = UUID.randomUUID();
        Chat chat = Chat.builder().chatId(UUID.randomUUID()).user1Id(user1Id).user2Id(user2Id).build();
        User otherUser = user(user2Id, "user2");

        when(userRepository.existsById(user1Id)).thenReturn(true);
        when(userRepository.existsById(user2Id)).thenReturn(true);
        when(chatRepository.findByUsers(user1Id, user2Id))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(chat));
        stubEmptyChatEnrichment(chat, otherUser);

        ChatDTO result = chatService.createChatIfNotExists(user1Id, user2Id);

        assertNotNull(result);
        assertEquals(user2Id, result.getOtherUserId());
        verify(chatRepository).insertIfAbsent(any(UUID.class), eq(user1Id), eq(user2Id), any(Instant.class));
    }

    @Test
    void createChatIfNotExists_returnsExistingChat() {
        UUID user1Id = UUID.randomUUID();
        UUID user2Id = UUID.randomUUID();
        Chat chat = Chat.builder().chatId(UUID.randomUUID()).user1Id(user2Id).user2Id(user1Id).build();

        when(userRepository.existsById(user1Id)).thenReturn(true);
        when(userRepository.existsById(user2Id)).thenReturn(true);
        when(chatRepository.findByUsers(user1Id, user2Id)).thenReturn(Optional.of(chat));
        stubEmptyChatEnrichment(chat, user(user2Id, "user2"));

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
        UUID firstOtherId = UUID.randomUUID();
        UUID secondOtherId = UUID.randomUUID();
        Chat first = Chat.builder()
                .chatId(UUID.randomUUID())
                .user1Id(userId)
                .user2Id(firstOtherId)
                .build();
        Chat second = Chat.builder()
                .chatId(UUID.randomUUID())
                .user1Id(secondOtherId)
                .user2Id(userId)
                .build();
        User firstOther = user(firstOtherId, "first");
        User secondOther = user(secondOtherId, "second");
        Instant sentAt = Instant.now();
        Message lastMessage = Message.builder()
                .chatId(first.getChatId())
                .senderId(userId)
                .content("Latest message")
                .sentAt(sentAt)
                .status(MessageStatus.SENT)
                .build();

        when(userRepository.existsById(userId)).thenReturn(true);
        when(chatRepository.findAllByParticipant(userId)).thenReturn(List.of(first, second));
        when(userRepository.findAllById(Set.of(firstOtherId, secondOtherId)))
                .thenReturn(List.of(firstOther, secondOther));
        when(messageRepository.findLatestMessagesForChats(Set.of(first.getChatId(), second.getChatId())))
                .thenReturn(List.of(lastMessage));
        when(mediaService.resolveUrlMap(Set.of())).thenReturn(Map.of());
        when(presenceService.isOnline(firstOtherId)).thenReturn(true);

        List<ChatDTO> result = chatService.getChatsForUser(userId);

        assertEquals(List.of(first.getChatId(), second.getChatId()),
                result.stream().map(ChatDTO::getChatId).toList());
        assertEquals(firstOtherId, result.getFirst().getOtherUserId());
        assertEquals("Latest message", result.getFirst().getLastMessageContent());
        assertEquals(sentAt, result.getFirst().getLastMessageTimestamp());
        assertEquals(MessageStatus.SENT, result.getFirst().getLastMessageStatus());
        assertEquals(true, result.getFirst().isLastMessageFromCurrentUser());
        assertEquals(true, result.getFirst().isOtherUserOnline());
        assertEquals(secondOtherId, result.get(1).getOtherUserId());
        assertEquals(null, result.get(1).getLastMessageTimestamp());

        verify(userRepository).findAllById(Set.of(firstOtherId, secondOtherId));
        verify(messageRepository).findLatestMessagesForChats(Set.of(first.getChatId(), second.getChatId()));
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
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        when(userRepository.findAllById(Set.of(user2Id))).thenReturn(List.of(user(user2Id, "user2")));
        when(userRepository.findAllById(Set.of(user1Id))).thenReturn(List.of(user(user1Id, "user1")));
        when(messageRepository.findLatestMessagesForChats(Set.of(chatId))).thenReturn(List.of());
        when(mediaService.resolveUrlMap(Set.of())).thenReturn(Map.of());

        assertEquals(user2Id, chatService.getChatById(chatId, user1Id).getOtherUserId());
        assertEquals(user1Id, chatService.getChatById(chatId, user2Id).getOtherUserId());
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

    private void stubEmptyChatEnrichment(Chat chat, User otherUser) {
        when(userRepository.findAllById(Set.of(otherUser.getUserId()))).thenReturn(List.of(otherUser));
        when(messageRepository.findLatestMessagesForChats(Set.of(chat.getChatId()))).thenReturn(List.of());
        when(mediaService.resolveUrlMap(Set.of())).thenReturn(Map.of());
    }

    private User user(UUID userId, String username) {
        return User.builder()
                .userId(userId)
                .username(username)
                .name("Name " + username)
                .build();
    }
}
