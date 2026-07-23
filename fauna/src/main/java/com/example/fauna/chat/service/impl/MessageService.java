package com.example.fauna.chat.service.impl;

import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.chat.repository.UserChatRepository;
import com.example.fauna.chat.model.exception.ChatNotFound;
import com.example.fauna.chat.model.dto.*;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.entity.MessageReaction;
import com.example.fauna.chat.model.enums.MessageReact;
import com.example.fauna.chat.model.enums.MessageStatus;
import com.example.fauna.chat.model.exception.InvalidMessageStatusTransition;
import com.example.fauna.chat.model.exception.MessageNotFound;
import com.example.fauna.chat.model.exception.MessageNotUpdatable;
import com.example.fauna.chat.repository.MessageReactionRepository;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.chat.service.contract.IMessageConversionService;
import com.example.fauna.chat.service.contract.IMessageService;
import com.example.fauna.social.util.BlockGuard;
import com.example.fauna._common.model.exception.InvalidOperation;
import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.UserChat;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.user.repository.UserRepository;
import com.example.fauna.cloud.service.impl.MediaService;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@AllArgsConstructor
@Transactional
public class MessageService implements IMessageService {
    private final UserRepository userRepository;
    private final ChatRepository chatRepository;
    private final UserChatRepository userChatRepository;
    private final MessageRepository messageRepository;
    private final BlockGuard blockGuard;
    private final MessageReactionRepository messageReactionRepository;
    private final IMessageConversionService messageConversionService;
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

    @Override
    public MessageDTO sendMessage(SendMessageDTO sendMessageDTO, UUID senderId) {
        UUID chatId = sendMessageDTO.getChatId();
        Chat chat = requireChat(chatId);

        if (!userRepository.existsById(senderId)) {
            throw new UserNotFound("Sender not found");
        }

        UUID receiverId = getOtherParticipantId(chat, senderId);
        blockGuard.assertNotBlocked(senderId, receiverId);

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

        if (sendMessageDTO.getClientMessageId() != null) {
            Optional<Message> existing = messageRepository.findByChatIdAndSenderIdAndClientMessageId(
                    chatId, senderId, sendMessageDTO.getClientMessageId());
            if (existing.isPresent()) {
                return messageConversionService.mapToMessageDTO(existing.get());
            }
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
                .clientMessageId(sendMessageDTO.getClientMessageId())
                .content(sendMessageDTO.getContent())
                .mediaId(sendMessageDTO.isFile() ? sendMessageDTO.getMediaId() : null)
                .replyToId(replyToId)
                .isFile(sendMessageDTO.isFile())
                .build();

        Message saved = messageRepository.saveAndFlush(message);
        MessageDTO savedDTO = messageConversionService.mapToMessageDTO(saved);

        Instant now = Instant.now();
        findOrCreateUserChat(chatId, receiverId);
        userChatRepository.incrementUnreadCount(chatId, receiverId, now);
        userChatRepository.touchUserChatsByChatId(chatId, now);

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
                .map(messageConversionService::mapToMessageDTO);
    }

    @Override
    public MessageDTO getMessageById(UUID messageId, UUID userId) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFound("Message not found"));

        if (userChatRepository.findByChatIdAndUserId(message.getChatId(), userId).isEmpty()) {
            throw new UserAccessDenied("You can only get messages in your own chats");
        }

        return messageConversionService.mapToMessageDTO(message);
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
        boolean wasUnread = message.getStatus() != MessageStatus.READ;

        Instant now = Instant.now();
        if (wasUnread) {
            userChatRepository.decrementUnreadCount(message.getChatId(), receiverId, now);
        }
        messageRepository.touchMessage(messageId, now);
        userChatRepository.touchUserChatsByChatId(message.getChatId(), now);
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
        userChatRepository.touchUserChatsByChatId(message.getChatId(), Instant.now());

        return messageConversionService.mapToMessageDTO(message);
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

        if (newStatus == MessageStatus.READ) {
            userChatRepository.decrementUnreadCount(message.getChatId(), userId, Instant.now());
        }
        return messageConversionService.mapToMessageDTO(message);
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

        blockGuard.assertNotBlocked(userId, message.getSenderId());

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

        messageRepository.touchMessage(messageId, Instant.now());

        return messageConversionService.mapToMessageReactionDTO(messageReaction);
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

        blockGuard.assertNotBlocked(userId, message.getSenderId());

        messageReactionRepository.delete(messageReaction);
        messageRepository.touchMessage(messageId, Instant.now());
    }

    private void assertParticipant(UUID chatId, UUID userId) {
        if (!userChatRepository.existsByChatIdAndUserId(chatId, userId)) {
            throw new UserAccessDenied("You can only sync messages in your own chats");
        }
    }

    @Override
    public Instant messageSyncFingerprint(UUID chatId, UUID userId) {
        assertParticipant(chatId, userId);
        return messageRepository.findMaxUpdatedAtForChat(chatId);
    }

    @Override
    public MessageSyncDTO getMessageSync(UUID chatId, UUID userId, Instant since, int limit, Instant now) {
        assertParticipant(chatId, userId);
        Instant cursor = since != null ? since : Instant.EPOCH;
        List<MessageDTO> items = messageRepository.findChangedForSync(chatId, cursor, limit).stream()
                .map(messageConversionService::mapToMessageDTO)
                .toList();
        return MessageSyncDTO.builder().items(items).nextSince(now).build();
    }
}
