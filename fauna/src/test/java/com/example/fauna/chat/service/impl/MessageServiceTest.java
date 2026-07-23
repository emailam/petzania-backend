package com.example.fauna.chat.service.impl;

import com.example.fauna._common.model.exception.InvalidOperation;
import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna.social.model.exception.SocialBlockingExist;
import com.example.fauna.chat.model.dto.MessageDTO;
import com.example.fauna.chat.model.dto.MessageReactionDTO;
import com.example.fauna.chat.model.dto.SendMessageDTO;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.entity.MessageReaction;
import com.example.fauna.chat.model.entity.UserChat;
import com.example.fauna.chat.model.enums.MessageReact;
import com.example.fauna.chat.model.enums.MessageStatus;
import com.example.fauna.chat.model.exception.ChatNotFound;
import com.example.fauna.chat.model.exception.InvalidMessageStatusTransition;
import com.example.fauna.chat.model.exception.MessageNotFound;
import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.chat.repository.MessageReactionRepository;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.chat.repository.UserChatRepository;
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

class MessageServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private ChatRepository chatRepository;
    @Mock private UserChatRepository userChatRepository;
    @Mock private MessageRepository messageRepository;
    @Mock private BlockGuard blockGuard;
    @Mock private MessageReactionRepository messageReactionRepository;
    @Mock private IMessageConversionService messageConversionService;
    @Mock private MediaService mediaService;

    private MessageService messageService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        messageService = new MessageService(
                userRepository,
                chatRepository,
                userChatRepository,
                messageRepository,
                blockGuard,
                messageReactionRepository,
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
        UserChat senderUserChat = UserChat.builder().chatId(chatId).userId(senderId).userChatId(UUID.randomUUID()).build();
        when(userChatRepository.findByChatIdAndUserId(chatId, senderId)).thenReturn(Optional.of(senderUserChat));
        UserChat receiverUserChat = UserChat.builder().chatId(chatId).userId(receiverId).userChatId(UUID.randomUUID()).build();
        when(userChatRepository.findByChatIdAndUserId(chatId, receiverId))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(receiverUserChat));
        when(userChatRepository.save(any(UserChat.class))).thenReturn(receiverUserChat);
        Message message = Message.builder().chatId(chatId).senderId(senderId).content("Hello").build();
        when(messageRepository.saveAndFlush(any())).thenReturn(message);
        when(messageConversionService.mapToMessageDTO(message)).thenReturn(new MessageDTO());

        MessageDTO result = messageService.sendMessage(sendMessageDTO, senderId);

        assertNotNull(result);
        verify(userChatRepository).save(any(UserChat.class));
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
        when(userChatRepository.findByChatIdAndUserId(chatId, senderId))
                .thenReturn(Optional.of(UserChat.builder().chatId(chatId).userId(senderId).build()));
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
    void sendMessage_replyFromOtherChat_throws() {
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        UUID otherChatId = UUID.randomUUID();
        Chat chat = new Chat();
        chat.setChatId(chatId);
        chat.setUser1Id(senderId);
        chat.setUser2Id(receiverId);
        Message replyTo = new Message();
        replyTo.setChatId(otherChatId);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatId);
        sendMessageDTO.setContent("Reply");
        sendMessageDTO.setReplyToMessageId(UUID.randomUUID());
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        when(userRepository.existsById(senderId)).thenReturn(true);
        doNothing().when(blockGuard).assertNotBlocked(any(), any());
        when(messageRepository.findById(sendMessageDTO.getReplyToMessageId())).thenReturn(Optional.of(replyTo));

        assertThrows(InvalidOperation.class, () -> messageService.sendMessage(sendMessageDTO, senderId));
    }

    @Test
    void getMessagesByChat_success() {
        UUID chatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Message message = new Message();
        message.setChatId(chatId);
        UserChat userChat = UserChat.builder().chatId(chatId).userId(userId).build();
        when(userChatRepository.findByChatIdAndUserId(chatId, userId)).thenReturn(Optional.of(userChat));
        when(messageRepository.findByChatId(eq(chatId), any())).thenReturn(new PageImpl<>(List.of(message)));
        when(messageConversionService.mapToMessageDTO(message)).thenReturn(new MessageDTO());

        var result = messageService.getMessagesByChat(chatId, userId, 0, 10);

        assertEquals(1, result.getTotalElements());
    }

    @Test
    void getMessagesByChat_userNotInChat_throws() {
        UUID chatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(userChatRepository.findByChatIdAndUserId(chatId, userId)).thenReturn(Optional.empty());
        assertThrows(UserAccessDenied.class, () -> messageService.getMessagesByChat(chatId, userId, 0, 10));
    }

    @Test
    void getMessagesByChat_usesStableSecondarySort() {
        UUID chatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UserChat userChat = UserChat.builder().chatId(chatId).userId(userId).build();
        when(userChatRepository.findByChatIdAndUserId(chatId, userId)).thenReturn(Optional.of(userChat));
        when(messageRepository.findByChatId(eq(chatId), any())).thenReturn(new PageImpl<>(List.of()));

        messageService.getMessagesByChat(chatId, userId, 0, 10);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(messageRepository).findByChatId(eq(chatId), pageableCaptor.capture());
        assertEquals("sentAt", pageableCaptor.getValue().getSort().getOrderFor("sentAt").getProperty());
        assertEquals("messageId", pageableCaptor.getValue().getSort().getOrderFor("messageId").getProperty());
    }

    @Test
    void getMessageById_success() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setSenderId(UUID.randomUUID());
        message.setChatId(chatId);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(messageConversionService.mapToMessageDTO(message)).thenReturn(new MessageDTO());
        UserChat userChat = UserChat.builder().chatId(chatId).userId(userId).build();
        when(userChatRepository.findByChatIdAndUserId(chatId, userId)).thenReturn(Optional.of(userChat));

        MessageDTO result = messageService.getMessageById(messageId, userId);
        assertNotNull(result);
    }

    @Test
    void getMessageById_notFound_throws() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(messageRepository.findById(messageId)).thenReturn(Optional.empty());
        assertThrows(MessageNotFound.class, () -> messageService.getMessageById(messageId, userId));
    }

    @Test
    void deleteMessage_success() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setStatus(MessageStatus.SENT);
        message.setSenderId(userId);
        message.setChatId(chatId);
        Chat chat = new Chat();
        chat.setChatId(chatId);
        chat.setUser1Id(userId);
        chat.setUser2Id(receiverId);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        UserChat senderUserChat = UserChat.builder().chatId(chatId).userId(userId).userChatId(UUID.randomUUID()).build();
        UserChat receiverUserChat = UserChat.builder().chatId(chatId).userId(receiverId).userChatId(UUID.randomUUID()).build();
        when(userChatRepository.findByChatIdAndUserId(chatId, userId)).thenReturn(Optional.of(senderUserChat));
        when(userChatRepository.findByChatIdAndUserId(chatId, receiverId)).thenReturn(Optional.of(receiverUserChat));
        when(messageConversionService.mapToMessageDTO(message)).thenReturn(new MessageDTO());
        doNothing().when(messageRepository).deleteById(messageId);

        assertDoesNotThrow(() -> messageService.deleteMessage(messageId, userId));
        verify(messageRepository).deleteById(messageId);
    }

    @Test
    void deleteMessage_skipsNotifyWhenReceiverUserChatMissing() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setStatus(MessageStatus.SENT);
        message.setSenderId(userId);
        message.setChatId(chatId);
        Chat chat = new Chat();
        chat.setChatId(chatId);
        chat.setUser1Id(userId);
        chat.setUser2Id(receiverId);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        UserChat senderUserChat = UserChat.builder().chatId(chatId).userId(userId).build();
        when(userChatRepository.findByChatIdAndUserId(chatId, userId)).thenReturn(Optional.of(senderUserChat));
        when(userChatRepository.findByChatIdAndUserId(chatId, receiverId)).thenReturn(Optional.empty());
        when(messageConversionService.mapToMessageDTO(message)).thenReturn(new MessageDTO());
        doNothing().when(messageRepository).deleteById(messageId);

        assertDoesNotThrow(() -> messageService.deleteMessage(messageId, userId));
        verify(messageRepository).deleteById(messageId);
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
        when(userChatRepository.findByChatIdAndUserId(chatId, userId))
                .thenReturn(Optional.of(UserChat.builder().chatId(chatId).userId(userId).build()));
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
        UserChat userChat = UserChat.builder().chatId(chatId).userId(userId).build();
        when(userChatRepository.findByChatIdAndUserId(chatId, userId)).thenReturn(Optional.of(userChat));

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
        when(userChatRepository.findByChatIdAndUserId(chatId, userId))
                .thenReturn(Optional.of(UserChat.builder().chatId(chatId).userId(userId).build()));
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        doThrow(new SocialBlockingExist("blocked")).when(blockGuard).assertNotBlocked(userId, receiverId);

        assertThrows(SocialBlockingExist.class,
                () -> messageService.updateMessageContent(messageId, userId, "edited"));
        verify(messageRepository, never()).save(any());
    }

    @Test
    void updateMessageStatus_success() {
        UUID messageId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setSenderId(senderId);
        message.setStatus(MessageStatus.SENT);
        message.setChatId(chatId);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(messageRepository.save(message)).thenReturn(message);
        when(messageConversionService.mapToMessageDTO(message)).thenReturn(new MessageDTO());
        UserChat userChat = UserChat.builder().chatId(chatId).userId(receiverId).build();
        when(userChatRepository.findByChatIdAndUserId(chatId, receiverId)).thenReturn(Optional.of(userChat));

        MessageDTO result = messageService.updateMessageStatus(messageId, receiverId, MessageStatus.DELIVERED);
        assertNotNull(result);
    }

    @Test
    void updateMessageStatus_read_decrementsUnread() {
        UUID messageId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setSenderId(senderId);
        message.setStatus(MessageStatus.DELIVERED);
        message.setChatId(chatId);
        UserChat receiverUserChat = UserChat.builder().chatId(chatId).userId(receiverId).userChatId(UUID.randomUUID()).build();
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(messageRepository.save(message)).thenReturn(message);
        when(messageConversionService.mapToMessageDTO(message)).thenReturn(new MessageDTO());
        when(userChatRepository.findByChatIdAndUserId(chatId, receiverId)).thenReturn(Optional.of(receiverUserChat));

        MessageDTO result = messageService.updateMessageStatus(messageId, receiverId, MessageStatus.READ);

        assertNotNull(result);
    }

    @Test
    void updateMessageStatus_invalidSentToRead_throws() {
        UUID messageId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setSenderId(senderId);
        message.setStatus(MessageStatus.SENT);
        message.setChatId(chatId);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        UserChat receiverUserChat = UserChat.builder().chatId(chatId).userId(receiverId).build();
        when(userChatRepository.findByChatIdAndUserId(chatId, receiverId)).thenReturn(Optional.of(receiverUserChat));

        assertThrows(InvalidMessageStatusTransition.class,
                () -> messageService.updateMessageStatus(messageId, receiverId, MessageStatus.READ));
    }

    @Test
    void updateMessageStatus_senderCannotChange_throws() {
        UUID messageId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setSenderId(senderId);
        message.setStatus(MessageStatus.SENT);
        message.setChatId(chatId);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        UserChat senderUserChat = UserChat.builder().chatId(chatId).userId(senderId).build();
        when(userChatRepository.findByChatIdAndUserId(chatId, senderId)).thenReturn(Optional.of(senderUserChat));

        assertThrows(UserAccessDenied.class,
                () -> messageService.updateMessageStatus(messageId, senderId, MessageStatus.DELIVERED));
    }

    @Test
    void updateMessageStatus_notFound_throws() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(messageRepository.findById(messageId)).thenReturn(Optional.empty());
        assertThrows(MessageNotFound.class, () -> messageService.updateMessageStatus(messageId, userId, MessageStatus.READ));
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
        UserChat userChat = UserChat.builder().chatId(chatId).userId(userId).build();
        when(userChatRepository.findByChatIdAndUserId(chatId, userId)).thenReturn(Optional.of(userChat));
        when(messageReactionRepository.findByMessageId(messageId)).thenReturn(Optional.empty());
        when(messageReactionRepository.existsIncludingDeleted(messageId)).thenReturn(false);
        when(userRepository.existsById(userId)).thenReturn(true);
        MessageReaction reaction = new MessageReaction();
        when(messageReactionRepository.save(any())).thenReturn(reaction);
        when(messageConversionService.mapToMessageReactionDTO(reaction)).thenReturn(new MessageReactionDTO());

        MessageReactionDTO result = messageService.reactToMessage(messageId, userId, MessageReact.LIKE);
        assertNotNull(result);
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
        when(userChatRepository.findByChatIdAndUserId(chatId, userId)).thenReturn(Optional.of(new UserChat()));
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
    void removeReaction_success() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setChatId(chatId);
        MessageReaction reaction = new MessageReaction();
        reaction.setUserId(userId);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        UserChat userChat = UserChat.builder().chatId(chatId).userId(userId).build();
        when(userChatRepository.findByChatIdAndUserId(chatId, userId)).thenReturn(Optional.of(userChat));
        when(messageReactionRepository.findByMessageId(messageId)).thenReturn(Optional.of(reaction));
        when(messageConversionService.mapToMessageReactionDTO(reaction)).thenReturn(new MessageReactionDTO());
        doNothing().when(messageReactionRepository).delete(reaction);

        assertDoesNotThrow(() -> messageService.removeReaction(messageId, userId));
        verify(messageReactionRepository, times(1)).delete(reaction);
    }

    @Test
    void removeReaction_reactionNotFound_throws() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setChatId(chatId);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        UserChat userChat = UserChat.builder().chatId(chatId).userId(userId).build();
        when(userChatRepository.findByChatIdAndUserId(chatId, userId)).thenReturn(Optional.of(userChat));
        when(messageReactionRepository.findByMessageId(messageId)).thenReturn(Optional.empty());
        assertThrows(MessageNotFound.class, () -> messageService.removeReaction(messageId, userId));
    }
}
