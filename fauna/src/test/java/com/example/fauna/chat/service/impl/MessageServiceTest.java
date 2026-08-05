package com.example.fauna.chat.service.impl;

import com.example.fauna._common.model.exception.InvalidOperation;
import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna.social.model.exception.SocialBlockingExist;
import com.example.fauna.chat.model.dto.MessageDTO;
import com.example.fauna.chat.model.dto.SendMessageDTO;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.enums.MessageReact;
import com.example.fauna.chat.model.enums.MessageStatus;
import com.example.fauna.chat.model.exception.ChatNotFound;
import com.example.fauna.chat.model.exception.MessageNotFound;
import com.example.fauna.chat.model.exception.MessageNotUpdatable;
import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.chat.service.contract.IMessageConversionService;
import com.example.fauna.cloud.service.impl.MediaService;
import com.example.fauna.social.util.BlockGuard;
import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MessageServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private ChatRepository chatRepository;
    @Mock private MessageRepository messageRepository;
    @Mock private BlockGuard blockGuard;
    @Mock private IMessageConversionService messageConversionService;
    @Mock private MediaService mediaService;

    private MessageService messageService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        messageService = new MessageService(
                userRepository,
                chatRepository,
                messageRepository,
                blockGuard,
                messageConversionService,
                mediaService
        );
    }

    @Test
    void sendMessage_success() {
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Chat chat = new Chat();
        chat.setChatId(chatId);
        chat.setUser1Id(senderId);
        chat.setUser2Id(receiverId);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatId);
        sendMessageDTO.setContent("Hello");

        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        when(userRepository.existsById(senderId)).thenReturn(true);
        doNothing().when(blockGuard).assertNotBlocked(any(), any());
        when(chatRepository.save(any(Chat.class))).thenReturn(chat);
        Message message = Message.builder().chatId(chatId).senderId(senderId).content("Hello").build();
        when(messageRepository.saveAndFlush(any())).thenReturn(message);
        when(messageConversionService.mapToMessageDTO(message)).thenReturn(new MessageDTO());

        MessageDTO result = messageService.sendMessage(sendMessageDTO, senderId);

        assertNotNull(result);
        verify(messageRepository).saveAndFlush(any(Message.class));
    }

    @Test
    void sendMessage_sameClientMessageId_returnsExistingWithoutDuplicate() {
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        UUID clientMessageId = UUID.randomUUID();
        Chat chat = new Chat();
        chat.setChatId(chatId);
        chat.setUser1Id(senderId);
        chat.setUser2Id(receiverId);

        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatId);
        sendMessageDTO.setContent("Hello");
        sendMessageDTO.setClientMessageId(clientMessageId);

        Message existing = Message.builder()
                .messageId(UUID.randomUUID())
                .chatId(chatId)
                .senderId(senderId)
                .clientMessageId(clientMessageId)
                .content("Hello")
                .build();
        MessageDTO existingDto = MessageDTO.builder().messageId(existing.getMessageId()).build();

        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        when(userRepository.existsById(senderId)).thenReturn(true);
        doNothing().when(blockGuard).assertNotBlocked(any(), any());
        when(messageRepository.findByChatIdAndSenderIdAndClientMessageId(chatId, senderId, clientMessageId))
                .thenReturn(Optional.of(existing));
        when(messageConversionService.mapToMessageDTO(existing)).thenReturn(existingDto);

        MessageDTO result = messageService.sendMessage(sendMessageDTO, senderId);

        assertEquals(existing.getMessageId(), result.getMessageId());
        verify(messageRepository, times(0)).saveAndFlush(any());
    }

    @Test
    void sendMessage_userNotFound_throws() {
        UUID senderId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Chat chat = new Chat();
        chat.setChatId(chatId);
        chat.setUser1Id(senderId);
        chat.setUser2Id(UUID.randomUUID());
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatId);
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        when(userRepository.existsById(senderId)).thenReturn(false);
        assertThrows(UserNotFound.class, () -> messageService.sendMessage(sendMessageDTO, senderId));
    }

    @Test
    void sendMessage_chatNotFound_throws() {
        UUID senderId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatId);
        when(chatRepository.findById(chatId)).thenReturn(Optional.empty());
        assertThrows(ChatNotFound.class, () -> messageService.sendMessage(sendMessageDTO, senderId));
    }

    @Test
    void sendMessage_blocked_throws() {
        UUID senderId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Chat chat = new Chat();
        chat.setChatId(chatId);
        chat.setUser1Id(senderId);
        chat.setUser2Id(UUID.randomUUID());
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatId);
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        when(userRepository.existsById(senderId)).thenReturn(true);
        doThrow(new SocialBlockingExist("blocked")).when(blockGuard).assertNotBlocked(any(), any());
        assertThrows(SocialBlockingExist.class, () -> messageService.sendMessage(sendMessageDTO, senderId));
    }

    @Test
    void sendMessage_fileMissingMediaId_throws() {
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Chat chat = new Chat();
        chat.setChatId(chatId);
        chat.setUser1Id(senderId);
        chat.setUser2Id(receiverId);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatId);
        sendMessageDTO.setFile(true);
        sendMessageDTO.setMediaId(null);

        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        when(userRepository.existsById(senderId)).thenReturn(true);
        doNothing().when(blockGuard).assertNotBlocked(any(), any());

        assertThrows(InvalidOperation.class, () -> messageService.sendMessage(sendMessageDTO, senderId));
        verify(messageRepository, never()).saveAndFlush(any());
    }

    @Test
    void getMessagesByChat_success() {
        UUID chatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Message message = new Message();
        message.setChatId(chatId);
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(Chat.builder()
                .chatId(chatId).user1Id(userId).user2Id(UUID.randomUUID()).build()));
        when(messageRepository.findByChatId(eq(chatId), any())).thenReturn(new PageImpl<>(List.of(message)));
        when(messageConversionService.mapToMessageDTO(message)).thenReturn(new MessageDTO());

        var result = messageService.getMessagesByChat(chatId, userId, 0, 10);

        assertEquals(1, result.getTotalElements());
    }

    @Test
    void getMessagesByChat_userNotInChat_throws() {
        UUID chatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(Chat.builder()
                .chatId(chatId).user1Id(UUID.randomUUID()).user2Id(UUID.randomUUID()).build()));
        assertThrows(UserAccessDenied.class, () -> messageService.getMessagesByChat(chatId, userId, 0, 10));
    }

    @Test
    void getMessagesByChat_usesStableSecondarySort() {
        UUID chatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(Chat.builder()
                .chatId(chatId).user1Id(userId).user2Id(UUID.randomUUID()).build()));
        when(messageRepository.findByChatId(eq(chatId), any())).thenReturn(new PageImpl<>(List.of()));

        messageService.getMessagesByChat(chatId, userId, 0, 10);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(messageRepository).findByChatId(eq(chatId), pageableCaptor.capture());
        assertEquals("sentAt", pageableCaptor.getValue().getSort().getOrderFor("sentAt").getProperty());
        assertEquals("messageId", pageableCaptor.getValue().getSort().getOrderFor("messageId").getProperty());
    }

    @Test
    void hasUnreadMessages_returnsRepositoryResult() {
        UUID userId = UUID.randomUUID();
        when(messageRepository.existsUnreadMessageForUser(userId)).thenReturn(true);

        assertTrue(messageService.hasUnreadMessages(userId));

        when(messageRepository.existsUnreadMessageForUser(userId)).thenReturn(false);
        assertFalse(messageService.hasUnreadMessages(userId));
    }

    @Test
    void deleteMessage_success() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Instant previousMessageTimestamp = Instant.parse("2026-08-01T08:00:00Z");
        Message message = new Message();
        message.setMessageId(messageId);
        message.setStatus(MessageStatus.SENT);
        message.setSenderId(userId);
        message.setChatId(chatId);
        Message previousMessage = new Message();
        previousMessage.setSentAt(previousMessageTimestamp);
        Chat chat = new Chat();
        chat.setChatId(chatId);
        chat.setUser1Id(userId);
        chat.setUser2Id(receiverId);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(messageRepository.findFirstByChatIdOrderBySentAtDescMessageIdDesc(chatId))
                .thenReturn(Optional.of(previousMessage));
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        when(messageConversionService.mapToMessageDTO(message)).thenReturn(new MessageDTO());
        doNothing().when(messageRepository).deleteById(messageId);

        assertDoesNotThrow(() -> messageService.deleteMessage(messageId, userId));
        verify(messageRepository).touchMessage(eq(messageId), any(Instant.class));
        verify(messageRepository).deleteById(messageId);
        verify(messageRepository).flush();
        verify(chatRepository).save(chat);
        assertEquals(previousMessageTimestamp, chat.getLastMessageTimestamp());
    }

    @Test
    void deleteMessage_notSender_throws() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setSenderId(senderId);
        message.setChatId(chatId);
        Chat chat = new Chat();
        chat.setChatId(chatId);
        chat.setUser1Id(userId);
        chat.setUser2Id(senderId);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

        assertThrows(UserAccessDenied.class, () -> messageService.deleteMessage(messageId, userId));
        verify(messageRepository, never()).deleteById(any());
    }

    @Test
    void deleteMessage_noMessagesRemain_usesChatCreationTimestamp() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Instant chatCreatedAt = Instant.parse("2026-08-01T07:00:00Z");
        Message message = new Message();
        message.setMessageId(messageId);
        message.setSenderId(userId);
        message.setChatId(chatId);
        Chat chat = new Chat();
        chat.setChatId(chatId);
        chat.setUser1Id(userId);
        chat.setUser2Id(receiverId);
        chat.setCreatedAt(chatCreatedAt);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(messageRepository.findFirstByChatIdOrderBySentAtDescMessageIdDesc(chatId))
                .thenReturn(Optional.empty());
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

        assertDoesNotThrow(() -> messageService.deleteMessage(messageId, userId));

        verify(chatRepository).save(chat);
        assertEquals(chatCreatedAt, chat.getLastMessageTimestamp());
    }

    @Test
    void deleteMessage_notFound_throws() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(messageRepository.findById(messageId)).thenReturn(Optional.empty());
        assertThrows(MessageNotFound.class, () -> messageService.deleteMessage(messageId, userId));
    }

    @Test
    void deleteMessage_blocked_throws() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setSenderId(userId);
        message.setChatId(chatId);
        Chat chat = new Chat();
        chat.setChatId(chatId);
        chat.setUser1Id(userId);
        chat.setUser2Id(receiverId);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        doThrow(new SocialBlockingExist("blocked")).when(blockGuard).assertNotBlocked(userId, receiverId);

        assertThrows(SocialBlockingExist.class, () -> messageService.deleteMessage(messageId, userId));
        verify(messageRepository, never()).deleteById(any());
    }

    @Test
    void updateMessageContent_success() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setSenderId(userId);
        message.setStatus(MessageStatus.SENT);
        message.setChatId(chatId);
        Chat chat = new Chat();
        chat.setChatId(chatId);
        chat.setUser1Id(userId);
        chat.setUser2Id(UUID.randomUUID());
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        when(messageRepository.save(message)).thenReturn(message);
        when(messageConversionService.mapToMessageDTO(message)).thenReturn(new MessageDTO());

        MessageDTO result = messageService.updateMessageContent(messageId, userId, "new content");
        assertNotNull(result);
    }

    @Test
    void updateMessageContent_notFound_throws() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(messageRepository.findById(messageId)).thenReturn(Optional.empty());
        assertThrows(MessageNotFound.class, () -> messageService.updateMessageContent(messageId, userId, "content"));
    }

    @Test
    void updateMessageContent_blocked_throws() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setSenderId(userId);
        message.setChatId(chatId);
        Chat chat = new Chat();
        chat.setChatId(chatId);
        chat.setUser1Id(userId);
        chat.setUser2Id(receiverId);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        doThrow(new SocialBlockingExist("blocked")).when(blockGuard).assertNotBlocked(userId, receiverId);

        assertThrows(SocialBlockingExist.class,
                () -> messageService.updateMessageContent(messageId, userId, "edited"));
        verify(messageRepository, never()).save(any());
    }

    @Test
    void updateMessageContent_notSender_throws() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setSenderId(senderId);
        message.setChatId(chatId);
        Chat chat = new Chat();
        chat.setChatId(chatId);
        chat.setUser1Id(userId);
        chat.setUser2Id(senderId);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

        assertThrows(UserAccessDenied.class,
                () -> messageService.updateMessageContent(messageId, userId, "edited"));
        verify(messageRepository, never()).save(any());
    }

    @Test
    void updateMessageContent_file_throws() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setSenderId(userId);
        message.setChatId(chatId);
        message.setFile(true);
        Chat chat = new Chat();
        chat.setChatId(chatId);
        chat.setUser1Id(userId);
        chat.setUser2Id(UUID.randomUUID());
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

        assertThrows(MessageNotUpdatable.class,
                () -> messageService.updateMessageContent(messageId, userId, "edited"));
        verify(messageRepository, never()).save(any());
    }

    @Test
    void markMessagesRead_success() {
        UUID upToMessageId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Instant sentAt = Instant.now();
        Message boundary = Message.builder()
                .messageId(upToMessageId)
                .chatId(chatId)
                .senderId(senderId)
                .sentAt(sentAt)
                .build();
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(Chat.builder()
                .chatId(chatId).user1Id(senderId).user2Id(receiverId).build()));
        when(messageRepository.findById(upToMessageId)).thenReturn(Optional.of(boundary));

        messageService.markMessagesRead(chatId, upToMessageId, receiverId);

        verify(messageRepository).markIncomingReadThrough(
                eq(chatId), eq(receiverId), eq(sentAt), eq(upToMessageId), any(Instant.class));
    }

    @Test
    void markMessagesRead_boundaryFromAnotherChat_throws() {
        UUID userId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        UUID upToMessageId = UUID.randomUUID();
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(Chat.builder()
                .chatId(chatId).user1Id(userId).user2Id(UUID.randomUUID()).build()));
        when(messageRepository.findById(upToMessageId)).thenReturn(Optional.of(Message.builder()
                .messageId(upToMessageId)
                .chatId(UUID.randomUUID())
                .sentAt(Instant.now())
                .build()));

        assertThrows(InvalidOperation.class,
                () -> messageService.markMessagesRead(chatId, upToMessageId, userId));
        verify(messageRepository, never()).markIncomingReadThrough(any(), any(), any(), any(), any());
    }

    @Test
    void markMessagesRead_boundaryNotFound_throws() {
        UUID userId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        UUID upToMessageId = UUID.randomUUID();
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(Chat.builder()
                .chatId(chatId).user1Id(userId).user2Id(UUID.randomUUID()).build()));
        when(messageRepository.findById(upToMessageId)).thenReturn(Optional.empty());

        assertThrows(MessageNotFound.class,
                () -> messageService.markMessagesRead(chatId, upToMessageId, userId));
    }

    @Test
    void markMessagesRead_nonParticipant_throws() {
        UUID userId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(Chat.builder()
                .chatId(chatId).user1Id(UUID.randomUUID()).user2Id(UUID.randomUUID()).build()));

        assertThrows(UserAccessDenied.class,
                () -> messageService.markMessagesRead(chatId, UUID.randomUUID(), userId));
        verify(messageRepository, never()).findById(any());
    }

    @Test
    void reactToMessage_success() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setSenderId(senderId);
        message.setChatId(chatId);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(Chat.builder()
                .chatId(chatId).user1Id(senderId).user2Id(userId).build()));
        when(messageRepository.save(message)).thenReturn(message);
        when(messageConversionService.mapToMessageDTO(message))
                .thenReturn(MessageDTO.builder().reaction(MessageReact.LIKE).build());

        MessageDTO result = messageService.reactToMessage(messageId, userId, MessageReact.LIKE);

        assertEquals(MessageReact.LIKE, result.getReaction());
        assertEquals(MessageReact.LIKE, message.getReaction());
    }

    @Test
    void reactToMessage_senderCannotReact_throws() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setSenderId(userId);
        message.setChatId(chatId);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(Chat.builder()
                .chatId(chatId).user1Id(userId).user2Id(UUID.randomUUID()).build()));
        assertThrows(UserAccessDenied.class, () -> messageService.reactToMessage(messageId, userId, MessageReact.LIKE));
    }

    @Test
    void reactToMessage_messageNotFound_throws() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(messageRepository.findById(messageId)).thenReturn(Optional.empty());
        assertThrows(MessageNotFound.class, () -> messageService.reactToMessage(messageId, userId, MessageReact.LIKE));
    }

    @Test
    void reactToMessage_blocked_throws() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setSenderId(senderId);
        message.setChatId(chatId);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(Chat.builder()
                .chatId(chatId).user1Id(senderId).user2Id(userId).build()));
        doThrow(new SocialBlockingExist("blocked")).when(blockGuard).assertNotBlocked(userId, senderId);

        assertThrows(SocialBlockingExist.class,
                () -> messageService.reactToMessage(messageId, userId, MessageReact.LIKE));
        verify(messageRepository, never()).save(any());
    }

    @Test
    void removeReaction_success() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setSenderId(senderId);
        message.setChatId(chatId);
        message.setReaction(MessageReact.LIKE);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(Chat.builder()
                .chatId(chatId).user1Id(userId).user2Id(senderId).build()));
        when(messageRepository.save(message)).thenReturn(message);

        assertDoesNotThrow(() -> messageService.removeReaction(messageId, userId));
        assertNull(message.getReaction());
        verify(messageRepository).save(message);
    }

    @Test
    void removeReaction_reactionNotFound_throws() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setSenderId(senderId);
        message.setChatId(chatId);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(Chat.builder()
                .chatId(chatId).user1Id(userId).user2Id(senderId).build()));
        assertThrows(MessageNotFound.class, () -> messageService.removeReaction(messageId, userId));
    }

    @Test
    void removeReaction_messageSender_throws() {
        UUID messageId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setSenderId(senderId);
        message.setChatId(chatId);
        message.setReaction(MessageReact.LIKE);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(Chat.builder()
                .chatId(chatId).user1Id(senderId).user2Id(UUID.randomUUID()).build()));

        assertThrows(UserAccessDenied.class, () -> messageService.removeReaction(messageId, senderId));
        verify(messageRepository, never()).save(any());
    }
}
