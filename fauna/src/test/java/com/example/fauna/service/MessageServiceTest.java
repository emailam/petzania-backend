package com.example.fauna.service;

import com.example.fauna.exception.chat.ChatNotFound;
import com.example.fauna.exception.message.*;
import com.example.fauna.exception.user.ForbiddenOperation;
import com.example.fauna.exception.user.InvalidOperation;
import com.example.fauna.exception.user.UserAccessDenied;
import com.example.fauna.exception.user.UserNotFound;
import com.example.fauna.model.dto.message.*;
import com.example.fauna.model.entity.friends_and_chats.Chat;
import com.example.fauna.model.entity.friends_and_chats.Message;
import com.example.fauna.model.entity.friends_and_chats.MessageReaction;
import com.example.fauna.model.entity.friends_and_chats.UserChat;
import com.example.fauna.model.entity.user_management.User;
import com.example.fauna.model.enumeration.MessageReact;
import com.example.fauna.model.enumeration.MessageStatus;
import com.example.fauna.repository.friends_and_chats.*;
import com.example.fauna.repository.user_management.UserRepository;
import com.example.fauna.service._impl.friends_and_chats.MessageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.support.AbstractMessageChannel;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MessageServiceTest {
    @Mock private UserRepository userRepository;
    @Mock private ChatRepository chatRepository;
    @Mock private UserChatRepository userChatRepository;
    @Mock private MessageRepository messageRepository;
    @Mock private BlockRepository blockRepository;
    @Mock private MessageReactionRepository messageReactionRepository;
    @Mock private IDTOConversionService dtoConversionService;

    private FakeMessagingTemplate messagingTemplate;
    private MessageService messageService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        messagingTemplate = new FakeMessagingTemplate();
        messageService = new MessageService(
                userRepository,
                chatRepository,
                userChatRepository,
                messageRepository,
                blockRepository,
                messageReactionRepository,
                dtoConversionService,
                messagingTemplate
        );
    }

    private static class FakeMessagingTemplate extends SimpMessagingTemplate {
        FakeMessagingTemplate() {
            super(new AbstractMessageChannel() {
                @Override
                protected boolean sendInternal(org.springframework.messaging.Message<?> message, long timeout) {
                    return true;
                }
            });
        }
    }

    @Test
    void sendMessage_success() {
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        User sender = new User(); sender.setUserId(senderId);
        User receiver = new User(); receiver.setUserId(receiverId);
        Chat chat = new Chat(); chat.setChatId(chatId);
        chat.setUser1(sender);
        chat.setUser2(receiver);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatId);
        sendMessageDTO.setContent("Hello");
        when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        when(blockRepository.existsByBlockerAndBlocked(any(), any())).thenReturn(false);
        when(chatRepository.save(any(Chat.class))).thenReturn(chat);
        UserChat senderUserChat = UserChat.builder().chat(chat).user(sender).userChatId(UUID.randomUUID()).build();
        when(userChatRepository.findByChat_ChatIdAndUser_UserId(chatId, senderId)).thenReturn(Optional.of(senderUserChat));
        when(userChatRepository.findByChat_ChatIdAndUser_UserId(chatId, receiverId)).thenReturn(Optional.empty());
        UserChat recreatedReceiverChat = UserChat.builder().chat(chat).user(receiver).userChatId(UUID.randomUUID()).unread(0).build();
        when(userChatRepository.save(any(UserChat.class))).thenReturn(recreatedReceiverChat);
        Message message = Message.builder().chat(chat).sender(sender).content("Hello").build();
        when(messageRepository.saveAndFlush(any())).thenReturn(message);
        MessageDTO messageDTO = new MessageDTO();
        when(dtoConversionService.mapToMessageDTO(message)).thenReturn(messageDTO);
        when(userChatRepository.getTotalUnreadCount(receiverId)).thenReturn(1L);
        when(userChatRepository.findByChat_ChatIdAndUser_UserId(chatId, receiverId))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(recreatedReceiverChat));

        MessageDTO result = messageService.sendMessage(sendMessageDTO, senderId);

        assertNotNull(result);
        verify(userChatRepository).save(any(UserChat.class));
        verify(userChatRepository).incrementUnreadCount(chatId, receiverId);
    }

    @Test
    void sendMessage_userNotFound_throws() {
        UUID senderId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatId); // FIX: Set chatId to avoid NPE
        // Mock chatRepository to return a valid chat with users
        Chat chat = new Chat();
        chat.setChatId(chatId);
        User user1 = new User(); user1.setUserId(UUID.randomUUID());
        User user2 = new User(); user2.setUserId(UUID.randomUUID());
        chat.setUser1(user1);
        chat.setUser2(user2);
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        when(userRepository.findById(senderId)).thenReturn(Optional.empty());
        assertThrows(UserNotFound.class, () -> messageService.sendMessage(sendMessageDTO, senderId));
    }

    @Test
    void sendMessage_chatNotFound_throws() {
        UUID senderId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        User sender = new User(); sender.setUserId(senderId);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatId);
        when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));
        when(chatRepository.findById(chatId)).thenReturn(Optional.empty());
        assertThrows(ChatNotFound.class, () -> messageService.sendMessage(sendMessageDTO, senderId));
    }

    @Test
    void sendMessage_blocked_throws() {
        UUID senderId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        User sender = new User(); sender.setUserId(senderId);
        Chat chat = new Chat(); chat.setChatId(chatId); // FIX: Set chatId
        // Set user1 and user2 on chat
        User user1 = new User(); user1.setUserId(senderId);
        User user2 = new User(); user2.setUserId(UUID.randomUUID());
        chat.setUser1(user1);
        chat.setUser2(user2);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatId); // FIX: Set chatId
        when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        when(blockRepository.existsByBlockerAndBlocked(any(), any())).thenReturn(true);
        assertThrows(ForbiddenOperation.class, () -> messageService.sendMessage(sendMessageDTO, senderId));
    }

    @Test
    void getMessagesByChat_success() {
        UUID chatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Chat chat = new Chat(); chat.setChatId(chatId);
        // Set user1 and user2 on chat
        User user1 = new User(); user1.setUserId(userId);
        User user2 = new User(); user2.setUserId(UUID.randomUUID());
        chat.setUser1(user1);
        chat.setUser2(user2);
        User user = new User(); user.setUserId(userId);
        Message message = new Message();
        message.setChat(chat);
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(messageRepository.findByChat_ChatId(eq(chatId), any())).thenReturn(new PageImpl<>(List.of(message)));
        when(dtoConversionService.mapToMessageDTO(message)).thenReturn(new MessageDTO());
        // Mock user chat access
        UserChat userChat = UserChat.builder().chat(chat).user(user).build();
        when(userChatRepository.findByChat_ChatIdAndUser_UserId(chatId, userId)).thenReturn(Optional.of(userChat));
        var result = messageService.getMessagesByChat(chatId, userId, 0, 10);
        assertEquals(1, result.getTotalElements());
    }

    @Test
    void getMessagesByChat_chatNotFound_throws() {
        UUID chatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        // Mock userChatRepository to return empty to trigger UserAccessDenied
        when(userChatRepository.findByChat_ChatIdAndUser_UserId(chatId, userId)).thenReturn(Optional.empty());
        assertThrows(UserAccessDenied.class, () -> messageService.getMessagesByChat(chatId, userId, 0, 10));
    }

    @Test
    void getMessagesByChat_userNotInChat_throws() {
        UUID chatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Chat chat = new Chat(); chat.setChatId(chatId);
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        when(userRepository.findById(userId)).thenReturn(Optional.empty());
        assertThrows(UserAccessDenied.class, () -> messageService.getMessagesByChat(chatId, userId, 0, 10));
    }

    @Test
    void getMessageById_success() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setSender(new User());
        // FIX: Set the chat!
        Chat chat = new Chat();
        chat.setChatId(UUID.randomUUID());
        message.setChat(chat);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(dtoConversionService.mapToMessageDTO(message)).thenReturn(new MessageDTO());
        UserChat userChat = UserChat.builder().chat(chat).user(new User()).build();
        when(userChatRepository.findByChat_ChatIdAndUser_UserId(any(), any())).thenReturn(Optional.of(userChat));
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
        User sender = new User(); sender.setUserId(userId);
        User receiver = new User(); receiver.setUserId(receiverId);
        message.setSender(sender);
        Chat chat = new Chat();
        chat.setChatId(chatId);
        chat.setUser1(sender);
        chat.setUser2(receiver);
        message.setChat(chat);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        doNothing().when(messageRepository).deleteById(messageId);
        UserChat senderUserChat = UserChat.builder().chat(chat).user(sender).userChatId(UUID.randomUUID()).build();
        UserChat receiverUserChat = UserChat.builder().chat(chat).user(receiver).userChatId(UUID.randomUUID()).unread(1).build();
        when(userChatRepository.findByChat_ChatIdAndUser_UserId(chatId, userId)).thenReturn(Optional.of(senderUserChat));
        when(userChatRepository.findByChat_ChatIdAndUser_UserId(chatId, receiverId)).thenReturn(Optional.of(receiverUserChat));
        when(dtoConversionService.mapToMessageDTO(message)).thenReturn(new MessageDTO());
        when(userChatRepository.getTotalUnreadCount(receiverId)).thenReturn(0L);

        assertDoesNotThrow(() -> messageService.deleteMessage(messageId, userId));

        verify(userChatRepository).decrementUnreadCount(chatId, receiverId);
        verify(messageRepository).deleteById(messageId);
    }

    @Test
    void deleteMessage_skipsUnreadWhenReceiverUserChatMissing() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        message.setStatus(MessageStatus.SENT);
        User sender = new User(); sender.setUserId(userId);
        User receiver = new User(); receiver.setUserId(receiverId);
        message.setSender(sender);
        Chat chat = new Chat();
        chat.setChatId(chatId);
        chat.setUser1(sender);
        chat.setUser2(receiver);
        message.setChat(chat);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        doNothing().when(messageRepository).deleteById(messageId);
        UserChat senderUserChat = UserChat.builder().chat(chat).user(sender).build();
        when(userChatRepository.findByChat_ChatIdAndUser_UserId(chatId, userId)).thenReturn(Optional.of(senderUserChat));
        when(userChatRepository.findByChat_ChatIdAndUser_UserId(chatId, receiverId)).thenReturn(Optional.empty());
        when(dtoConversionService.mapToMessageDTO(message)).thenReturn(new MessageDTO());

        assertDoesNotThrow(() -> messageService.deleteMessage(messageId, userId));

        verify(userChatRepository).decrementUnreadCount(chatId, receiverId);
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
    void updateMessageContent_success() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        User sender = new User(); sender.setUserId(userId);
        message.setSender(sender);
        message.setStatus(MessageStatus.SENT);
        // Set the chat and its users!
        Chat chat = new Chat();
        chat.setChatId(UUID.randomUUID());
        User user1 = new User(); user1.setUserId(userId);
        User user2 = new User(); user2.setUserId(UUID.randomUUID());
        chat.setUser1(user1);
        chat.setUser2(user2);
        message.setChat(chat);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(messageRepository.save(message)).thenReturn(message);
        when(dtoConversionService.mapToMessageDTO(message)).thenReturn(new MessageDTO());
        // Mock user chat access
        UserChat userChat = UserChat.builder().chat(chat).user(sender).build();
        when(userChatRepository.findByChat_ChatIdAndUser_UserId(chat.getChatId(), userId)).thenReturn(Optional.of(userChat));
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
    void updateMessageStatus_read_decrementsUnread() {
        UUID messageId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        User sender = new User(); sender.setUserId(senderId);
        User receiver = new User(); receiver.setUserId(receiverId);
        message.setSender(sender);
        message.setStatus(MessageStatus.DELIVERED);
        Chat chat = new Chat();
        chat.setChatId(chatId);
        chat.setUser1(sender);
        chat.setUser2(receiver);
        message.setChat(chat);
        UserChat receiverUserChat = UserChat.builder().chat(chat).user(receiver).userChatId(UUID.randomUUID()).unread(1).build();
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(messageRepository.save(message)).thenReturn(message);
        when(dtoConversionService.mapToMessageDTO(message)).thenReturn(new MessageDTO());
        when(userChatRepository.findByChat_ChatIdAndUser_UserId(chatId, receiverId)).thenReturn(Optional.of(receiverUserChat));
        when(userChatRepository.getTotalUnreadCount(receiverId)).thenReturn(0L);

        MessageDTO result = messageService.updateMessageStatus(messageId, receiverId, MessageStatus.READ);

        assertNotNull(result);
        verify(userChatRepository).decrementUnreadCount(chatId, receiverId);
    }

    @Test
    void updateMessageStatus_invalidSentToRead_throws() {
        UUID messageId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        User sender = new User(); sender.setUserId(senderId);
        User receiver = new User(); receiver.setUserId(receiverId);
        message.setSender(sender);
        message.setStatus(MessageStatus.SENT);
        Chat chat = new Chat();
        chat.setChatId(UUID.randomUUID());
        chat.setUser1(sender);
        chat.setUser2(receiver);
        message.setChat(chat);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        UserChat receiverUserChat = UserChat.builder().chat(chat).user(receiver).build();
        when(userChatRepository.findByChat_ChatIdAndUser_UserId(chat.getChatId(), receiverId)).thenReturn(Optional.of(receiverUserChat));

        assertThrows(InvalidMessageStatusTransition.class,
                () -> messageService.updateMessageStatus(messageId, receiverId, MessageStatus.READ));
    }

    @Test
    void updateMessageStatus_senderCannotChange_throws() {
        UUID messageId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        User sender = new User(); sender.setUserId(senderId);
        message.setSender(sender);
        message.setStatus(MessageStatus.SENT);
        Chat chat = new Chat();
        chat.setChatId(UUID.randomUUID());
        chat.setUser1(sender);
        chat.setUser2(new User());
        message.setChat(chat);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        UserChat senderUserChat = UserChat.builder().chat(chat).user(sender).build();
        when(userChatRepository.findByChat_ChatIdAndUser_UserId(chat.getChatId(), senderId)).thenReturn(Optional.of(senderUserChat));

        assertThrows(UserAccessDenied.class,
                () -> messageService.updateMessageStatus(messageId, senderId, MessageStatus.DELIVERED));
    }

    @Test
    void sendMessage_replyFromOtherChat_throws() {
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        UUID chatId = UUID.randomUUID();
        UUID otherChatId = UUID.randomUUID();
        User sender = new User(); sender.setUserId(senderId);
        User receiver = new User(); receiver.setUserId(receiverId);
        Chat chat = new Chat(); chat.setChatId(chatId);
        chat.setUser1(sender);
        chat.setUser2(receiver);
        Chat otherChat = new Chat(); otherChat.setChatId(otherChatId);
        Message replyTo = new Message();
        replyTo.setChat(otherChat);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatId);
        sendMessageDTO.setContent("Reply");
        sendMessageDTO.setReplyToMessageId(UUID.randomUUID());
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
        when(userRepository.findById(senderId)).thenReturn(Optional.of(sender));
        when(blockRepository.existsByBlockerAndBlocked(any(), any())).thenReturn(false);
        when(messageRepository.findById(sendMessageDTO.getReplyToMessageId())).thenReturn(Optional.of(replyTo));

        assertThrows(InvalidOperation.class, () -> messageService.sendMessage(sendMessageDTO, senderId));
    }

    @Test
    void getMessagesByChat_usesStableSecondarySort() {
        UUID chatId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Chat chat = new Chat(); chat.setChatId(chatId);
        User user = new User(); user.setUserId(userId);
        chat.setUser1(user);
        chat.setUser2(new User());
        UserChat userChat = UserChat.builder().chat(chat).user(user).build();
        when(userChatRepository.findByChat_ChatIdAndUser_UserId(chatId, userId)).thenReturn(Optional.of(userChat));
        when(messageRepository.findByChat_ChatId(eq(chatId), any())).thenReturn(new PageImpl<>(List.of()));

        messageService.getMessagesByChat(chatId, userId, 0, 10);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(messageRepository).findByChat_ChatId(eq(chatId), pageableCaptor.capture());
        assertEquals("sentAt", pageableCaptor.getValue().getSort().getOrderFor("sentAt").getProperty());
        assertEquals("messageId", pageableCaptor.getValue().getSort().getOrderFor("messageId").getProperty());
    }

    @Test
    void updateMessageStatus_success() {
        UUID messageId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        User sender = new User(); sender.setUserId(senderId);
        User receiver = new User(); receiver.setUserId(receiverId);
        message.setSender(sender);
        message.setStatus(MessageStatus.SENT);
        Chat chat = new Chat();
        chat.setChatId(UUID.randomUUID());
        chat.setUser1(sender);
        chat.setUser2(receiver);
        message.setChat(chat);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        when(messageRepository.save(message)).thenReturn(message);
        when(dtoConversionService.mapToMessageDTO(message)).thenReturn(new MessageDTO());
        UserChat userChat = UserChat.builder().chat(chat).user(receiver).build();
        when(userChatRepository.findByChat_ChatIdAndUser_UserId(chat.getChatId(), receiverId)).thenReturn(Optional.of(userChat));
        MessageDTO result = messageService.updateMessageStatus(messageId, receiverId, MessageStatus.DELIVERED);
        assertNotNull(result);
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
        Message message = new Message();
        message.setMessageId(messageId);
        // Set the chat and its users!
        Chat chat = new Chat();
        chat.setChatId(UUID.randomUUID());
        User user1 = new User(); user1.setUserId(userId);
        User user2 = new User(); user2.setUserId(UUID.randomUUID());
        chat.setUser1(user1);
        chat.setUser2(user2);
        message.setChat(chat);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        UserChat userChat = UserChat.builder().chat(chat).user(new User()).build();
        when(userChatRepository.findByChat_ChatIdAndUser_UserId(chat.getChatId(), userId)).thenReturn(Optional.of(userChat));
        MessageReaction reaction = new MessageReaction();
        when(messageReactionRepository.save(any())).thenReturn(reaction);
        MessageReactionDTO reactionDTO = new MessageReactionDTO();
        when(dtoConversionService.mapToMessageReactionDTO(reaction)).thenReturn(reactionDTO);
        when(userRepository.findById(userId)).thenReturn(Optional.of(new User()));
        MessageReactionDTO result = messageService.reactToMessage(messageId, userId, MessageReact.LIKE);
        assertNotNull(result);
    }

    @Test
    void reactToMessage_messageNotFound_throws() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(messageRepository.findById(messageId)).thenReturn(Optional.empty());
        assertThrows(MessageNotFound.class, () -> messageService.reactToMessage(messageId, userId, MessageReact.LIKE));
    }

    @Test
    void getChatIdFromMessageId_success() {
        UUID messageId = UUID.randomUUID();
        Message message = new Message();
        Chat chat = new Chat();
        chat.setChatId(UUID.randomUUID());
        message.setChat(chat);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        UUID result = messageService.getChatIdFromMessageId(messageId);
        assertNotNull(result);
    }

    @Test
    void getChatIdFromMessageId_notFound_throws() {
        UUID messageId = UUID.randomUUID();
        when(messageRepository.findById(messageId)).thenReturn(Optional.empty());
        assertThrows(MessageNotFound.class, () -> messageService.getChatIdFromMessageId(messageId));
    }

    @Test
    void removeReaction_success() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        MessageReaction reaction = new MessageReaction();
        // FIX: Set message and chat with user1 and user2
        Message message = new Message();
        message.setMessageId(messageId);
        Chat chat = new Chat();
        chat.setChatId(UUID.randomUUID());
        User user1 = new User(); user1.setUserId(UUID.randomUUID());
        User user2 = new User(); user2.setUserId(UUID.randomUUID());
        chat.setUser1(user1);
        chat.setUser2(user2);
        message.setChat(chat);
        reaction.setMessage(message);
        when(messageReactionRepository.findByMessage_MessageIdAndUser_UserId(messageId, userId)).thenReturn(Optional.of(reaction));
        doNothing().when(messageReactionRepository).delete(reaction);
        // Mock user chat access if needed
        UserChat userChat = UserChat.builder().chat(chat).user(new User()).build();
        when(userChatRepository.findByChat_ChatIdAndUser_UserId(chat.getChatId(), userId)).thenReturn(Optional.of(userChat));
        assertDoesNotThrow(() -> messageService.removeReaction(messageId, userId));
        verify(messageReactionRepository, times(1)).delete(reaction);
    }

    @Test
    void removeReaction_notFound_throws() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(messageReactionRepository.findByMessage_MessageIdAndUser_UserId(messageId, userId)).thenReturn(Optional.empty());
        assertThrows(MessageNotFound.class, () -> messageService.removeReaction(messageId, userId));
    }

    @Test
    void getReactionsForMessage_success() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Message message = new Message();
        message.setMessageId(messageId);
        // Set the chat and its users!
        Chat chat = new Chat();
        chat.setChatId(UUID.randomUUID());
        User user1 = new User(); user1.setUserId(userId);
        User user2 = new User(); user2.setUserId(UUID.randomUUID());
        chat.setUser1(user1);
        chat.setUser2(user2);
        message.setChat(chat);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(message));
        MessageReaction reaction = new MessageReaction();
        when(messageReactionRepository.findByMessage_MessageId(messageId)).thenReturn(List.of(reaction));
        when(dtoConversionService.mapToMessageReactionDTO(reaction)).thenReturn(new MessageReactionDTO());
        // Mock user chat access
        UserChat userChat = UserChat.builder().chat(chat).user(new User()).build();
        when(userChatRepository.findByChat_ChatIdAndUser_UserId(chat.getChatId(), userId)).thenReturn(Optional.of(userChat));
        List<MessageReactionDTO> result = messageService.getReactionsForMessage(messageId, userId);
        assertEquals(1, result.size());
    }

    @Test
    void getReactionsForMessage_messageNotFound_throws() {
        UUID messageId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(messageRepository.findById(messageId)).thenReturn(Optional.empty());
        assertThrows(MessageNotFound.class, () -> messageService.getReactionsForMessage(messageId, userId));
    }
} 