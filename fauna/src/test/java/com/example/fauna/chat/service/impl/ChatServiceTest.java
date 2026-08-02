package com.example.fauna.chat.service.impl;

import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna.social.model.exception.SocialBlockingExist;
import com.example.fauna.chat.model.dto.ChatDTO;
import com.example.fauna.chat.model.dto.UpdateUserChatDTO;
import com.example.fauna.chat.model.dto.UserChatDTO;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.UserChat;
import com.example.fauna.chat.model.exception.ChatNotFound;
import com.example.fauna.chat.model.exception.UserChatNotFound;
import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.chat.repository.UserChatRepository;
import com.example.fauna.chat.service.contract.IChatConversionService;
import com.example.fauna.social.util.BlockGuard;
import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatServiceTest {

    @Mock private ChatRepository chatRepository;
    @Mock private UserChatRepository userChatRepository;
    @Mock private BlockGuard blockGuard;
    @Mock private UserRepository userRepository;
    @Mock private IChatConversionService chatConversionService;

    @InjectMocks
    private ChatService chatService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    @Test
    void createChatIfNotExists_success() {
        UUID user1Id = UUID.randomUUID();
        UUID user2Id = UUID.randomUUID();
        Chat chat = Chat.builder().user1Id(user1Id).user2Id(user2Id).build();
        ChatDTO chatDTO = new ChatDTO();

        when(userRepository.existsById(user1Id)).thenReturn(true);
        when(userRepository.existsById(user2Id)).thenReturn(true);
        doNothing().when(blockGuard).assertNotBlocked(user1Id, user2Id);
        when(chatRepository.findByUsers(user1Id, user2Id)).thenReturn(Optional.empty());
        when(chatRepository.save(any())).thenReturn(chat);
        when(userChatRepository.existsByChatIdAndUserId(any(), any())).thenReturn(false);
        when(userChatRepository.saveAndFlush(any(UserChat.class))).thenAnswer(inv -> inv.getArgument(0));
        when(chatConversionService.mapToChatDTO(chat)).thenReturn(chatDTO);

        ChatDTO result = chatService.createChatIfNotExists(user1Id, user2Id);

        assertNotNull(result);
        verify(chatRepository, times(1)).save(any());
    }

    @Test
    void createChatIfNotExists_selfChat_throws() {
        UUID userId = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> chatService.createChatIfNotExists(userId, userId));
    }

    @Test
    void createChatIfNotExists_userNotFound_throws() {
        UUID user1Id = UUID.randomUUID();
        UUID user2Id = UUID.randomUUID();
        when(userRepository.existsById(user1Id)).thenReturn(false);
        assertThrows(UserNotFound.class, () -> chatService.createChatIfNotExists(user1Id, user2Id));
    }

    @Test
    void createChatIfNotExists_blocked_throws() {
        UUID user1Id = UUID.randomUUID();
        UUID user2Id = UUID.randomUUID();
        when(userRepository.existsById(user1Id)).thenReturn(true);
        when(userRepository.existsById(user2Id)).thenReturn(true);
        doThrow(new SocialBlockingExist("blocked")).when(blockGuard).assertNotBlocked(user1Id, user2Id);
        assertThrows(SocialBlockingExist.class, () -> chatService.createChatIfNotExists(user1Id, user2Id));
    }

    @Test
    void createChatIfNotExists_alreadyExists_returnsExisting() {
        UUID user1Id = UUID.randomUUID();
        UUID user2Id = UUID.randomUUID();
        Chat chat = Chat.builder().user1Id(user1Id).user2Id(user2Id).build();
        ChatDTO chatDTO = new ChatDTO();

        when(userRepository.existsById(user1Id)).thenReturn(true);
        when(userRepository.existsById(user2Id)).thenReturn(true);
        doNothing().when(blockGuard).assertNotBlocked(user1Id, user2Id);
        when(chatRepository.findByUsers(user1Id, user2Id)).thenReturn(Optional.of(chat));
        when(userChatRepository.existsByChatIdAndUserId(any(), any())).thenReturn(true);
        when(chatConversionService.mapToChatDTO(chat)).thenReturn(chatDTO);

        ChatDTO result = chatService.createChatIfNotExists(user1Id, user2Id);

        assertNotNull(result);
        verify(chatRepository, never()).save(any());
    }

    @Test
    void createChatIfNotExists_reversedOrder_returnsExisting() {
        UUID user1Id = UUID.randomUUID();
        UUID user2Id = UUID.randomUUID();
        Chat chat = Chat.builder().user1Id(user2Id).user2Id(user1Id).build();
        ChatDTO chatDTO = new ChatDTO();

        when(userRepository.existsById(user1Id)).thenReturn(true);
        when(userRepository.existsById(user2Id)).thenReturn(true);
        doNothing().when(blockGuard).assertNotBlocked(user1Id, user2Id);
        when(chatRepository.findByUsers(user1Id, user2Id)).thenReturn(Optional.of(chat));
        when(chatConversionService.mapToChatDTO(chat)).thenReturn(chatDTO);
        when(userChatRepository.existsByChatIdAndUserId(any(), eq(user1Id))).thenReturn(true);
        when(userChatRepository.existsByChatIdAndUserId(any(), eq(user2Id))).thenReturn(true);

        ChatDTO result = chatService.createChatIfNotExists(user1Id, user2Id);

        assertNotNull(result);
        verify(chatRepository, never()).save(any());
    }

    @Test
    void createChatIfNotExists_handlesDuplicateConstraint() {
        UUID user1Id = UUID.randomUUID();
        UUID user2Id = UUID.randomUUID();
        Chat existingChat = Chat.builder().user1Id(user1Id).user2Id(user2Id).build();
        ChatDTO chatDTO = new ChatDTO();

        when(userRepository.existsById(user1Id)).thenReturn(true);
        when(userRepository.existsById(user2Id)).thenReturn(true);
        doNothing().when(blockGuard).assertNotBlocked(user1Id, user2Id);
        when(chatRepository.findByUsers(user1Id, user2Id))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(existingChat));
        when(chatRepository.save(any())).thenThrow(new DataIntegrityViolationException("duplicate chat pair"));
        when(chatConversionService.mapToChatDTO(existingChat)).thenReturn(chatDTO);
        when(userChatRepository.existsByChatIdAndUserId(any(), any())).thenReturn(true);

        ChatDTO result = chatService.createChatIfNotExists(user1Id, user2Id);

        assertNotNull(result);
        verify(chatRepository, times(1)).save(any());
        verify(chatRepository, times(2)).findByUsers(user1Id, user2Id);
    }

    @Test
    void createChatIfNotExists_userChatDuplicate_continues() {
        UUID user1Id = UUID.randomUUID();
        UUID user2Id = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Chat chat = Chat.builder().chatId(chatId).user1Id(user1Id).user2Id(user2Id).build();
        ChatDTO chatDTO = new ChatDTO();

        when(userRepository.existsById(user1Id)).thenReturn(true);
        when(userRepository.existsById(user2Id)).thenReturn(true);
        doNothing().when(blockGuard).assertNotBlocked(user1Id, user2Id);
        when(chatRepository.findByUsers(user1Id, user2Id)).thenReturn(Optional.of(chat));
        when(userChatRepository.existsByChatIdAndUserId(chatId, user1Id)).thenReturn(false);
        when(userChatRepository.existsByChatIdAndUserId(chatId, user2Id)).thenReturn(false);
        when(userChatRepository.saveAndFlush(any(UserChat.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate user chat"));
        when(chatConversionService.mapToChatDTO(chat)).thenReturn(chatDTO);

        ChatDTO result = chatService.createChatIfNotExists(user1Id, user2Id);

        assertNotNull(result);
        verify(userChatRepository, times(2)).saveAndFlush(any(UserChat.class));
    }

    @Test
    void getChatById_success() {
        UUID chatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID otherUserId = UUID.randomUUID();
        Chat chat = Chat.builder().chatId(chatId).user1Id(userId).user2Id(otherUserId).build();
        ChatDTO chatDTO = new ChatDTO();

        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        when(chatConversionService.mapToChatDTO(chat)).thenReturn(chatDTO);

        ChatDTO result = chatService.getChatById(chatId, userId);
        assertNotNull(result);
    }

    @Test
    void getChatById_user2Access_success() {
        UUID chatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Chat chat = Chat.builder().chatId(chatId).user1Id(UUID.randomUUID()).user2Id(userId).build();
        ChatDTO chatDTO = new ChatDTO();
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        when(chatConversionService.mapToChatDTO(chat)).thenReturn(chatDTO);
        ChatDTO result = chatService.getChatById(chatId, userId);
        assertNotNull(result);
    }

    @Test
    void getChatById_notFound_throws() {
        UUID chatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(chatRepository.findById(chatId)).thenReturn(Optional.empty());
        assertThrows(ChatNotFound.class, () -> chatService.getChatById(chatId, userId));
    }

    @Test
    void getChatById_accessDenied_throws() {
        UUID chatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Chat chat = Chat.builder().chatId(chatId).user1Id(UUID.randomUUID()).user2Id(UUID.randomUUID()).build();
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        assertThrows(UserAccessDenied.class, () -> chatService.getChatById(chatId, userId));
    }

    @Test
    void getUserChatById_success() {
        UUID chatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UserChat userChat = UserChat.builder().build();
        UserChatDTO userChatDTO = new UserChatDTO();
        when(userChatRepository.findByChatIdAndUserId(chatId, userId)).thenReturn(Optional.of(userChat));
        when(chatConversionService.mapToUserChatDTO(userChat)).thenReturn(userChatDTO);
        UserChatDTO result = chatService.getUserChatById(chatId, userId);
        assertNotNull(result);
    }

    @Test
    void getUserChatById_notFound_throws() {
        UUID chatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(userChatRepository.findByChatIdAndUserId(chatId, userId)).thenReturn(Optional.empty());
        assertThrows(UserChatNotFound.class, () -> chatService.getUserChatById(chatId, userId));
    }

    @Test
    void partialUpdateUserChat_success() {
        UUID chatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UpdateUserChatDTO updateDTO = new UpdateUserChatDTO();
        UserChat userChat = UserChat.builder().build();
        UserChatDTO userChatDTO = new UserChatDTO();
        when(userChatRepository.findByChatIdAndUserId(chatId, userId)).thenReturn(Optional.of(userChat));
        when(userChatRepository.save(userChat)).thenReturn(userChat);
        when(chatConversionService.mapToUserChatDTO(userChat)).thenReturn(userChatDTO);
        UserChatDTO result = chatService.partialUpdateUserChat(chatId, userId, updateDTO);
        assertNotNull(result);
    }

    @Test
    void partialUpdateUserChat_notFound_throws() {
        UUID chatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UpdateUserChatDTO updateDTO = new UpdateUserChatDTO();
        when(userChatRepository.findByChatIdAndUserId(chatId, userId)).thenReturn(Optional.empty());
        assertThrows(UserChatNotFound.class, () -> chatService.partialUpdateUserChat(chatId, userId, updateDTO));
    }

    @Test
    void deleteUserChatById_success() {
        UUID userChatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        UserChat userChat = UserChat.builder().userId(userId).chatId(chatId).userChatId(userChatId).build();
        when(userChatRepository.findById(userChatId)).thenReturn(Optional.of(userChat));

        chatService.deleteUserChatById(userChatId, userId);

        verify(userChatRepository).deleteById(userChatId);
    }

    @Test
    void deleteUserChatById_notFound_throws() {
        UUID userChatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(userChatRepository.findById(userChatId)).thenReturn(Optional.empty());
        assertThrows(UserChatNotFound.class, () -> chatService.deleteUserChatById(userChatId, userId));
    }

    @Test
    void deleteUserChatById_accessDenied_throws() {
        UUID userChatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UserChat userChat = UserChat.builder().userId(UUID.randomUUID()).build();
        when(userChatRepository.findById(userChatId)).thenReturn(Optional.of(userChat));
        assertThrows(UserAccessDenied.class, () -> chatService.deleteUserChatById(userChatId, userId));
    }
}
