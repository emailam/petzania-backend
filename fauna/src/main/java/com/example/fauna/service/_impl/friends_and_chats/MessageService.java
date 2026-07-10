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
import com.example.fauna.model.enumeration.EventType;
import com.example.fauna.model.enumeration.MediaPurpose;
import com.example.fauna.model.enumeration.MessageReact;
import com.example.fauna.model.enumeration.MessageStatus;
import com.example.fauna.repository.friends_and_chats.*;
import com.example.fauna.repository.user_management.UserRepository;
import com.example.fauna.service.IDTOConversionService;
import com.example.fauna.service.friends_and_chats.IMessageService;
import com.example.fauna.service._impl.user_management.MediaService;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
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
    private final MediaService mediaService;

    private Chat requireChat(UUID chatId) {
        return chatRepository.findById(chatId)
                .orElseThrow(() -> new ChatNotFound("Chat not found"));
    }

    private UUID getOtherParticipantId(Chat chat, UUID userId) {
        if (chat.getUser1Id().equals(userId)) {
            return chat.getUser2Id();
        }
        return chat.getUser1Id();
    }

    private UUID getOtherParticipantId(UUID chatId, UUID userId) {
        return getOtherParticipantId(requireChat(chatId), userId);
    }

    private UserChat findOrCreateUserChat(UUID chatId, UUID userId) {
        return userChatRepository.findByChatIdAndUserId(chatId, userId)
                .orElseGet(() -> userChatRepository.save(UserChat.builder()
                        .chatId(chatId)
                        .userId(userId)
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
        userChatRepository.findByChatIdAndUserId(chatId, userId).ifPresent(userChat -> {
            UnreadCountUpdateDTO unreadCountUpdateDTO = new UnreadCountUpdateDTO();
            unreadCountUpdateDTO.setTotalUnreadCount(userChatRepository.getTotalUnreadCount(userId));
            unreadCountUpdateDTO.setUserChatUnreadCount(userChat.getUnread());
            unreadCountUpdateDTO.setUserChatId(userChat.getUserChatId());
            notifyUserWithUnreadCount(userId, unreadCountUpdateDTO);
        });
    }

    @Override
    public MessageDTO sendMessage(SendMessageDTO sendMessageDTO, UUID senderId) {
        UUID chatId = sendMessageDTO.getChatId();
        Chat chat = requireChat(chatId);

        if (!userRepository.existsById(senderId)) {
            throw new UserNotFound("Sender not found");
        }

        UUID receiverId = getOtherParticipantId(chat, senderId);

        if (blockRepository.existsByBlockerIdAndBlockedId(senderId, receiverId)
                || blockRepository.existsByBlockerIdAndBlockedId(receiverId, senderId)) {
            throw new ForbiddenOperation("Cannot Perform this Operation due to existing block relationship");
        }

        UUID replyToId = null;
        if (sendMessageDTO.getReplyToMessageId() != null) {
            Message replyTo = messageRepository.findById(sendMessageDTO.getReplyToMessageId())
                    .orElseThrow(() -> new MessageNotFound("Replied-to message not found"));
            if (!replyTo.getChatId().equals(chatId)) {
                throw new InvalidOperation("Reply-to message must belong to the same chat");
            }
            replyToId = replyTo.getMessageId();
        }

        if (userChatRepository.findByChatIdAndUserId(chatId, senderId).isEmpty()) {
            throw new UserAccessDenied("You can only send messages in your own chats");
        }

        if (sendMessageDTO.isFile()) {
            if (sendMessageDTO.getMediaId() == null) {
                throw new InvalidOperation("Media ID is required for file messages");
            }
            mediaService.assertMediaForPurpose(
                    List.of(sendMessageDTO.getMediaId()), MediaPurpose.CHAT_ATTACHMENT, senderId);
        }

        chat.setLastMessageTimestamp(Instant.now());
        chatRepository.save(chat);

        Message message = Message.builder()
                .chatId(chatId)
                .senderId(senderId)
                .content(sendMessageDTO.getContent())
                .mediaId(sendMessageDTO.isFile() ? sendMessageDTO.getMediaId() : null)
                .replyToId(replyToId)
                .isFile(sendMessageDTO.isFile())
                .build();

        log.info("Saving the message: {}", message);
        Message saved = messageRepository.saveAndFlush(message);
        MessageDTO savedDTO = dtoConversionService.mapToMessageDTO(saved);

        findOrCreateUserChat(chatId, receiverId);
        userChatRepository.incrementUnreadCount(chatId, receiverId);

        messagingTemplate.convertAndSend(
                "/topic/" + receiverId.toString() + "/messages",
                new MessageEventDTO(savedDTO, EventType.SEND)
        );

        publishUnreadCountUpdate(chatId, receiverId);
        return savedDTO;
    }

    @Override
    public Page<MessageDTO> getMessagesByChat(UUID chatId, UUID userId, int page, int size) {
        if (userChatRepository.findByChatIdAndUserId(chatId, userId).isEmpty()) {
            throw new UserAccessDenied("You can only get messages in your own chats");
        }

        Pageable pageable = PageRequest.of(page, size, Sort.by(
                Sort.Order.desc("sentAt"),
                Sort.Order.desc("messageId")
        ));
        return messageRepository.findByChatId(chatId, pageable)
                .map(dtoConversionService::mapToMessageDTO);
    }

    @Override
    public MessageDTO getMessageById(UUID messageId, UUID userId) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFound("Message not found"));

        if (userChatRepository.findByChatIdAndUserId(message.getChatId(), userId).isEmpty()) {
            throw new UserAccessDenied("You can only get messages in your own chats");
        }

        return dtoConversionService.mapToMessageDTO(message);
    }

    @Override
    public void deleteMessage(UUID messageId, UUID userId) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFound("Message not found"));

        if (userChatRepository.findByChatIdAndUserId(message.getChatId(), userId).isEmpty()) {
            throw new UserAccessDenied("You can only delete messages in your own chats");
        }

        if (!message.getSenderId().equals(userId)) {
            throw new UserAccessDenied("You can only delete messages that you sent");
        }

        UUID receiverId = getOtherParticipantId(message.getChatId(), userId);

        MessageDTO deletedMessageDTO = dtoConversionService.mapToMessageDTO(message);
        boolean wasUnread = message.getStatus() != MessageStatus.READ;
        messagingTemplate.convertAndSend(
                "/topic/" + receiverId.toString() + "/messages",
                new MessageEventDTO(deletedMessageDTO, EventType.DELETE)
        );

        if (wasUnread) {
            userChatRepository.decrementUnreadCount(message.getChatId(), receiverId);
            publishUnreadCountUpdate(message.getChatId(), receiverId);
        }
        messageRepository.deleteById(messageId);
    }

    @Override
    public MessageDTO updateMessageContent(UUID messageId, UUID userId, String content) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFound("Message not found"));

        if (userChatRepository.findByChatIdAndUserId(message.getChatId(), userId).isEmpty()) {
            throw new UserAccessDenied("You can only update messages in your own chats");
        }

        if (!message.getSenderId().equals(userId)) {
            throw new UserAccessDenied("You can only update messages that you sent");
        }

        if (message.isFile()) {
            throw new MessageNotUpdatable("The message is a file and can't be updated");
        }

        message.setContent(content);
        message.setEdited(true);
        message = messageRepository.save(message);

        UUID receiverId = getOtherParticipantId(message.getChatId(), userId);

        MessageDTO updatedMessageDTO = dtoConversionService.mapToMessageDTO(message);
        messagingTemplate.convertAndSend(
                "/topic/" + receiverId.toString() + "/messages",
                new MessageEventDTO(updatedMessageDTO, EventType.EDIT)
        );
        return updatedMessageDTO;
    }

    @Override
    public MessageDTO updateMessageStatus(UUID messageId, UUID userId, MessageStatus newStatus) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFound("Message not found"));

        if (userChatRepository.findByChatIdAndUserId(message.getChatId(), userId).isEmpty()) {
            throw new UserAccessDenied("You can only update messages in your own chats");
        }

        if (message.getSenderId().equals(userId)) {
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

        MessageDTO updatedMessageDTO = dtoConversionService.mapToMessageDTO(message);

        messagingTemplate.convertAndSend(
                "/topic/" + message.getSenderId() + "/messages",
                new MessageEventDTO(updatedMessageDTO, EventType.UPDATE_STATUS)
        );

        if (newStatus == MessageStatus.READ) {
            userChatRepository.decrementUnreadCount(message.getChatId(), userId);
            publishUnreadCountUpdate(message.getChatId(), userId);
        }
        return updatedMessageDTO;
    }

    @Override
    public MessageReactionDTO reactToMessage(UUID messageId, UUID userId, MessageReact reactionType) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFound("Message not found"));

        if (userChatRepository.findByChatIdAndUserId(message.getChatId(), userId).isEmpty()) {
            throw new UserAccessDenied("You can only react to messages in your own chats");
        }

        if (message.getSenderId().equals(userId)) {
            throw new UserAccessDenied("You cannot react to your own message");
        }

        MessageReaction messageReaction;
        Optional<MessageReaction> existingReaction = messageReactionRepository.findByMessageId(messageId);
        if (existingReaction.isPresent()) {
            MessageReaction reaction = existingReaction.get();
            if (!reaction.getUserId().equals(userId)) {
                throw new UserAccessDenied("Only the other participant can react to this message");
            }
            reaction.setReactionType(reactionType);
            messageReaction = messageReactionRepository.save(reaction);
        } else if (messageReactionRepository.existsIncludingDeleted(messageId)) {
            messageReactionRepository.restoreReaction(messageId, userId, reactionType.name());
            messageReaction = messageReactionRepository.findByMessageId(messageId)
                    .orElseThrow(() -> new MessageNotFound("Reaction not found"));
        } else {
            if (!userRepository.existsById(userId)) {
                throw new UserNotFound("User not found");
            }
            messageReaction = messageReactionRepository.save(MessageReaction.builder()
                    .messageId(messageId)
                    .userId(userId)
                    .reactionType(reactionType)
                    .build());
        }

        MessageReactionDTO messageReactionDTO = dtoConversionService.mapToMessageReactionDTO(messageReaction);
        messagingTemplate.convertAndSend(
                "/topic/" + message.getSenderId() + "/reactions",
                new MessageReactionEventDTO(messageReactionDTO, EventType.REACT)
        );

        return messageReactionDTO;
    }

    @Override
    public void removeReaction(UUID messageId, UUID userId) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFound("Message not found"));

        if (userChatRepository.findByChatIdAndUserId(message.getChatId(), userId).isEmpty()) {
            throw new UserAccessDenied("You can only remove reactions in your own chats");
        }

        MessageReaction messageReaction = messageReactionRepository.findByMessageId(messageId)
                .orElseThrow(() -> new MessageNotFound("Reaction not found"));

        if (!messageReaction.getUserId().equals(userId)) {
            throw new UserAccessDenied("You can only remove your own reaction");
        }

        MessageReactionDTO messageReactionDTO = dtoConversionService.mapToMessageReactionDTO(messageReaction);
        messageReactionRepository.delete(messageReaction);

        messagingTemplate.convertAndSend(
                "/topic/" + message.getSenderId() + "/reactions",
                new MessageReactionEventDTO(messageReactionDTO, EventType.REMOVE_REACT)
        );
    }

    @Override
    public long getTotalUnreadCount(UUID userId) {
        long result = userChatRepository.getTotalUnreadCount(userId);
        log.info("Total unread count for user: {} equals: {}", userId, result);
        return result;
    }
}
