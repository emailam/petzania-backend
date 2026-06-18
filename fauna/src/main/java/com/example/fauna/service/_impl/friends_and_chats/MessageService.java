package com.example.fauna.service._impl.friends_and_chats;

import com.example.fauna.exception.chat.ChatNotFound;
import com.example.fauna.exception.message.InvalidMessageStatusTransition;
import com.example.fauna.exception.message.MessageNotFound;
import com.example.fauna.exception.message.MessageNotUpdatable;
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
import com.example.fauna.model.enumeration.EventType;
import com.example.fauna.model.enumeration.MessageReact;
import com.example.fauna.model.enumeration.MessageStatus;
import com.example.fauna.repository.friends_and_chats.*;
import com.example.fauna.repository.user_management.UserRepository;
import com.example.fauna.service.IDTOConversionService;
import com.example.fauna.service.friends_and_chats.IMessageService;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@AllArgsConstructor
@Transactional
@Slf4j
public class MessageService implements IMessageService {
    private final UserRepository userRepository;
    private final ChatRepository chatRepository;
    private final UserChatRepository userChatRepository;
    private final MessageRepository messageRepository;
    private final BlockRepository blockRepository;
    private final MessageReactionRepository messageReactionRepository;
    private final IDTOConversionService dtoConversionService;
    private final SimpMessagingTemplate messagingTemplate;

    private User getOtherParticipant(Chat chat, UUID userId) {
        if (chat.getUser1().getUserId().equals(userId)) {
            return chat.getUser2();
        }
        return chat.getUser1();
    }

    private UserChat findOrCreateUserChat(Chat chat, User user) {
        return userChatRepository.findByChat_ChatIdAndUser_UserId(chat.getChatId(), user.getUserId())
                .orElseGet(() -> userChatRepository.save(UserChat.builder()
                        .chat(chat)
                        .user(user)
                        .pinned(false)
                        .unread(0)
                        .muted(false)
                        .build()));
    }

    private void notifyUserWithUnreadCount(UUID userId, UnreadCountUpdateDTO unreadCountUpdateDTO) {
        log.info("Notifying user: {} with unread count update dto: {}", userId, unreadCountUpdateDTO);
        messagingTemplate.convertAndSend(
                "/topic/" + userId.toString() + "/unread-count",
                unreadCountUpdateDTO
        );
    }

    private void publishUnreadCountUpdate(UUID chatId, UUID userId) {
        userChatRepository.findByChat_ChatIdAndUser_UserId(chatId, userId).ifPresent(userChat -> {
            UnreadCountUpdateDTO unreadCountUpdateDTO = new UnreadCountUpdateDTO();
            unreadCountUpdateDTO.setTotalUnreadCount(userChatRepository.getTotalUnreadCount(userId));
            unreadCountUpdateDTO.setUserChatUnreadCount(userChat.getUnread());
            unreadCountUpdateDTO.setUserChatId(userChat.getUserChatId());
            notifyUserWithUnreadCount(userId, unreadCountUpdateDTO);
        });
    }

    @Override
    public MessageDTO sendMessage(SendMessageDTO sendMessageDTO, UUID senderId) {
        Chat chat = chatRepository.findById(sendMessageDTO.getChatId())
                .orElseThrow(() -> new ChatNotFound("Chat not found"));

        User sender = userRepository.findById(senderId)
                .orElseThrow(() -> new UserNotFound("Sender not found"));

        User receiver = getOtherParticipant(chat, senderId);

        if (blockRepository.existsByBlockerAndBlocked(sender, receiver) || blockRepository.existsByBlockerAndBlocked(receiver, sender)) {
            throw new ForbiddenOperation("Cannot Perform this Operation due to existing block relationship");
        }

        Message replyTo = null;
        if (sendMessageDTO.getReplyToMessageId() != null) {
            replyTo = messageRepository.findById(sendMessageDTO.getReplyToMessageId())
                    .orElseThrow(() -> new MessageNotFound("Replied-to message not found"));
            if (!replyTo.getChat().getChatId().equals(chat.getChatId())) {
                throw new InvalidOperation("Reply-to message must belong to the same chat");
            }
        }

        if (userChatRepository.findByChat_ChatIdAndUser_UserId(chat.getChatId(), senderId).isEmpty()) {
            throw new UserAccessDenied("You can only send messages in your own chats");
        }

        chat.setLastMessageTimestamp(LocalDateTime.now());
        chat = chatRepository.save(chat);

        Message message = Message.builder()
                .chat(chat)
                .sender(sender)
                .content(sendMessageDTO.getContent())
                .replyTo(replyTo)
                .isFile(sendMessageDTO.isFile())
                .build();

        log.info("Saving the message: {}", message);
        Message saved = messageRepository.saveAndFlush(message);
        MessageDTO savedDTO = dtoConversionService.mapToMessageDTO(saved);

        findOrCreateUserChat(chat, receiver);
        userChatRepository.incrementUnreadCount(chat.getChatId(), receiver.getUserId());

        messagingTemplate.convertAndSend(
                "/topic/" + receiver.getUserId().toString() + "/messages",
                new MessageEventDTO(savedDTO, EventType.SEND)
        );

        publishUnreadCountUpdate(chat.getChatId(), receiver.getUserId());
        return savedDTO;
    }

    @Override
    public Page<MessageDTO> getMessagesByChat(UUID chatId, UUID userId, int page, int size) {
        if (userChatRepository.findByChat_ChatIdAndUser_UserId(chatId, userId).isEmpty()) {
            throw new UserAccessDenied("You can only get messages in your own chats");
        }

        Pageable pageable = PageRequest.of(page, size, Sort.by(
                Sort.Order.desc("sentAt"),
                Sort.Order.desc("messageId")
        ));
        Page<Message> messagePage = messageRepository.findByChat_ChatId(chatId, pageable);

        return messagePage.map(dtoConversionService::mapToMessageDTO);
    }

    @Override
    public MessageDTO getMessageById(UUID messageId, UUID userId) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFound("Message not found"));

        if (userChatRepository.findByChat_ChatIdAndUser_UserId(message.getChat().getChatId(), userId).isEmpty()) {
            throw new UserAccessDenied("You can only get messages in your own chats");
        }

        return dtoConversionService.mapToMessageDTO(message);
    }

    @Override
    public void deleteMessage(UUID messageId, UUID userId) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFound("Message not found"));

        if (userChatRepository.findByChat_ChatIdAndUser_UserId(message.getChat().getChatId(), userId).isEmpty()) {
            throw new UserAccessDenied("You can only delete messages in your own chats");
        }

        if (!message.getSender().getUserId().equals(userId)) {
            throw new UserAccessDenied("You can only delete messages that you sent");
        }

        User receiver = getOtherParticipant(message.getChat(), userId);

        MessageDTO deletedMessageDTO = dtoConversionService.mapToMessageDTO(message);
        boolean wasUnread = message.getStatus() != MessageStatus.READ;
        messagingTemplate.convertAndSend(
                "/topic/" + receiver.getUserId().toString() + "/messages",
                new MessageEventDTO(deletedMessageDTO, EventType.DELETE)
        );

        if (wasUnread) {
            userChatRepository.decrementUnreadCount(message.getChat().getChatId(), receiver.getUserId());
            publishUnreadCountUpdate(message.getChat().getChatId(), receiver.getUserId());
        }
        messageRepository.deleteById(messageId);
    }

    @Override
    public MessageDTO updateMessageContent(UUID messageId, UUID userId, String content) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFound("Message not found"));

        if (userChatRepository.findByChat_ChatIdAndUser_UserId(message.getChat().getChatId(), userId).isEmpty()) {
            throw new UserAccessDenied("You can only update messages in your own chats");
        }

        if (!message.getSender().getUserId().equals(userId)) {
            throw new UserAccessDenied("You can only update messages that you sent");
        }

        if (message.isFile()) {
            throw new MessageNotUpdatable("The message is a file and can't be updated");
        }

        message.setContent(content);
        message.setEdited(true);
        message = messageRepository.save(message);

        User receiver = getOtherParticipant(message.getChat(), userId);

        MessageDTO updatedMessageDTO = dtoConversionService.mapToMessageDTO(message);
        messagingTemplate.convertAndSend(
                "/topic/" + receiver.getUserId().toString() + "/messages",
                new MessageEventDTO(updatedMessageDTO, EventType.EDIT)
        );
        return updatedMessageDTO;
    }

    @Override
    public MessageDTO updateMessageStatus(UUID messageId, UUID userId, MessageStatus newStatus) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFound("Message not found"));

        if (userChatRepository.findByChat_ChatIdAndUser_UserId(message.getChat().getChatId(), userId).isEmpty()) {
            throw new UserAccessDenied("You can only update messages in your own chats");
        }

        if (message.getSender().getUserId().equals(userId)) {
            throw new UserAccessDenied("Sender cannot update message status");
        }

        MessageStatus currentStatus = message.getStatus();

        boolean validTransition =
                (currentStatus == MessageStatus.SENT && newStatus == MessageStatus.DELIVERED) ||
                        (currentStatus == MessageStatus.DELIVERED && newStatus == MessageStatus.READ);

        if (!validTransition) {
            throw new InvalidMessageStatusTransition(String.format(
                    "Invalid status update from %s to %s. Allowed transitions are: SENT → DELIVERED, DELIVERED → READ.",
                    currentStatus, newStatus
            ));
        }

        message.setStatus(newStatus);
        message = messageRepository.save(message);

        User sender = message.getSender();
        MessageDTO updatedMessageDTO = dtoConversionService.mapToMessageDTO(message);

        messagingTemplate.convertAndSend(
                "/topic/" + sender.getUserId() + "/messages",
                new MessageEventDTO(updatedMessageDTO, EventType.UPDATE_STATUS)
        );

        if (newStatus == MessageStatus.READ) {
            userChatRepository.decrementUnreadCount(message.getChat().getChatId(), userId);
            publishUnreadCountUpdate(message.getChat().getChatId(), userId);
        }
        return updatedMessageDTO;
    }

    @Override
    public MessageReactionDTO reactToMessage(UUID messageId, UUID userId, MessageReact reactionType) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFound("Message not found"));

        if (userChatRepository.findByChat_ChatIdAndUser_UserId(message.getChat().getChatId(), userId).isEmpty()) {
            throw new UserAccessDenied("You can only react to messages in your own chats");
        }

        Optional<MessageReaction> existingReaction = messageReactionRepository
                .findByMessage_MessageIdAndUser_UserId(messageId, userId);

        MessageReaction reaction;
        if (existingReaction.isPresent()) {
            reaction = existingReaction.get();
            reaction.setReactionType(reactionType);
        } else {
            reaction = MessageReaction.builder()
                    .message(message)
                    .user(userRepository.findById(userId)
                            .orElseThrow(() -> new UserNotFound("User not found")))
                    .reactionType(reactionType)
                    .build();
        }

        MessageReaction messageReaction = messageReactionRepository.save(reaction);

        User receiver = getOtherParticipant(message.getChat(), userId);

        MessageReactionDTO messageReactionDTO = dtoConversionService.mapToMessageReactionDTO(messageReaction);
        messagingTemplate.convertAndSend(
                "/topic/" + receiver.getUserId().toString() + "/reactions",
                new MessageReactionEventDTO(messageReactionDTO, EventType.REACT)
        );

        return messageReactionDTO;
    }

    @Override
    public void removeReaction(UUID messageId, UUID userId) {
        MessageReaction messageReaction = messageReactionRepository
                .findByMessage_MessageIdAndUser_UserId(messageId, userId)
                .orElseThrow(() -> new MessageNotFound("Reaction not found"));

        Message message = messageReaction.getMessage();
        MessageReactionDTO messageReactionDTO = dtoConversionService.mapToMessageReactionDTO(messageReaction);

        messageReactionRepository.delete(messageReaction);

        User receiver = getOtherParticipant(message.getChat(), userId);
        messagingTemplate.convertAndSend(
                "/topic/" + receiver.getUserId().toString() + "/reactions",
                new MessageReactionEventDTO(messageReactionDTO, EventType.REMOVE_REACT)
        );
    }

    @Override
    public List<MessageReactionDTO> getReactionsForMessage(UUID messageId, UUID userId) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFound("Message not found"));

        if (userChatRepository.findByChat_ChatIdAndUser_UserId(message.getChat().getChatId(), userId).isEmpty()) {
            throw new UserAccessDenied("You can only view reactions in your own chats");
        }

        List<MessageReaction> reactions = messageReactionRepository.findByMessage_MessageId(messageId);
        return reactions.stream()
                .map(dtoConversionService::mapToMessageReactionDTO)
                .toList();
    }

    @Override
    public UUID getChatIdFromMessageId(UUID messageId) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFound("Message not found"));
        return message.getChat().getChatId();
    }

    @Override
    public long getTotalUnreadCount(UUID userId) {
        long result = userChatRepository.getTotalUnreadCount(userId);
        log.info("Total unread count for user: {} equals: {}", userId, result);
        return result;
    }
}
