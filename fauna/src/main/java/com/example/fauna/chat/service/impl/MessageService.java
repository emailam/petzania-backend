package com.example.fauna.chat.service.impl;

import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.chat.model.exception.ChatNotFound;
import com.example.fauna.chat.model.dto.*;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.enums.MessageReact;
import com.example.fauna.chat.model.exception.MessageNotFound;
import com.example.fauna.chat.model.exception.MessageNotUpdatable;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.chat.service.contract.IMessageConversionService;
import com.example.fauna.chat.service.contract.IMessageService;
import com.example.fauna.social.util.BlockGuard;
import com.example.fauna._common.model.exception.InvalidOperation;
import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.chat.model.entity.Chat;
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
    private final MessageRepository messageRepository;
    private final BlockGuard blockGuard;
    private final IMessageConversionService messageConversionService;
    private final MediaService mediaService;

    private Chat requireChat(UUID chatId) {
        return chatRepository.findById(chatId)
                .orElseThrow(() -> new ChatNotFound("Chat not found"));
    }

    private Chat requireParticipant(UUID chatId, UUID userId) {
        Chat chat = requireChat(chatId);
        if (!chat.getUser1Id().equals(userId) && !chat.getUser2Id().equals(userId)) {
            throw new UserAccessDenied("You can only access messages in your own chats");
        }
        return chat;
    }

    private UUID getOtherParticipantId(Chat chat, UUID userId) {
        if (chat.getUser1Id().equals(userId)) {
            return chat.getUser2Id();
        }
        if (chat.getUser2Id().equals(userId)) {
            return chat.getUser1Id();
        }
        throw new UserAccessDenied("You can only access messages in your own chats");
    }

    @Override
    public MessageDTO sendMessage(SendMessageDTO sendMessageDTO, UUID senderId) {
        UUID chatId = sendMessageDTO.getChatId();
        Chat chat = requireParticipant(chatId, senderId);

        if (!userRepository.existsById(senderId)) {
            throw new UserNotFound("Sender not found");
        }

        UUID receiverId = getOtherParticipantId(chat, senderId);
        blockGuard.assertNotBlocked(senderId, receiverId);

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
                .isFile(sendMessageDTO.isFile())
                .build();

        Message saved = messageRepository.saveAndFlush(message);
        MessageDTO savedDTO = messageConversionService.mapToMessageDTO(saved);

        return savedDTO;
    }

    @Override
    public Page<MessageDTO> getMessagesByChat(UUID chatId, UUID userId, int page, int size) {
        requireParticipant(chatId, userId);

        Pageable pageable = PageRequest.of(page, size, Sort.by(
                Sort.Order.desc("sentAt"),
                Sort.Order.desc("messageId")
        ));
        return messageRepository.findByChatId(chatId, pageable)
                .map(messageConversionService::mapToMessageDTO);
    }

    @Override
    public boolean hasUnreadMessages(UUID userId) {
        return messageRepository.existsUnreadMessageForUser(userId);
    }

    @Override
    public void deleteMessage(UUID messageId, UUID userId) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFound("Message not found"));

        Chat chat = requireParticipant(message.getChatId(), userId);

        if (!message.getSenderId().equals(userId)) {
            throw new UserAccessDenied("You can only delete messages that you sent");
        }

        UUID otherId = getOtherParticipantId(chat, userId);
        blockGuard.assertNotBlocked(userId, otherId);

        Instant now = Instant.now();
        messageRepository.touchMessage(messageId, now);
        messageRepository.deleteById(messageId);
        messageRepository.flush();

        Instant latestRemainingMessageTimestamp = messageRepository
                .findFirstByChatIdOrderBySentAtDescMessageIdDesc(chat.getChatId())
                .map(Message::getSentAt)
                .orElse(chat.getCreatedAt());
        chat.setLastMessageTimestamp(latestRemainingMessageTimestamp);
        chatRepository.save(chat);
    }

    @Override
    public MessageDTO updateMessageContent(UUID messageId, UUID userId, String content) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFound("Message not found"));

        Chat chat = requireParticipant(message.getChatId(), userId);

        if (!message.getSenderId().equals(userId)) {
            throw new UserAccessDenied("You can only update messages that you sent");
        }

        UUID otherId = getOtherParticipantId(chat, userId);
        blockGuard.assertNotBlocked(userId, otherId);

        if (message.isFile()) {
            throw new MessageNotUpdatable("The message is a file and can't be updated");
        }

        message.setContent(content);
        message.setEdited(true);
        message = messageRepository.save(message);

        return messageConversionService.mapToMessageDTO(message);
    }

    @Override
    public void markMessagesRead(UUID chatId, UUID upToMessageId, UUID userId) {
        requireParticipant(chatId, userId);

        Message boundary = messageRepository.findById(upToMessageId)
                .orElseThrow(() -> new MessageNotFound("Boundary message not found"));
        if (!boundary.getChatId().equals(chatId)) {
            throw new InvalidOperation("Boundary message must belong to the chat");
        }

        messageRepository.markIncomingReadThrough(
                chatId,
                userId,
                boundary.getSentAt(),
                boundary.getMessageId(),
                Instant.now()
        );
    }

    @Override
    public MessageDTO reactToMessage(UUID messageId, UUID userId, MessageReact reactionType) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFound("Message not found"));

        requireParticipant(message.getChatId(), userId);

        if (message.getSenderId().equals(userId)) {
            throw new UserAccessDenied("You cannot react to your own message");
        }

        blockGuard.assertNotBlocked(userId, message.getSenderId());

        message.setReaction(reactionType);
        message = messageRepository.save(message);
        return messageConversionService.mapToMessageDTO(message);
    }

    @Override
    public void removeReaction(UUID messageId, UUID userId) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFound("Message not found"));

        requireParticipant(message.getChatId(), userId);

        if (message.getReaction() == null) {
            throw new MessageNotFound("Reaction not found");
        }

        if (message.getSenderId().equals(userId)) {
            throw new UserAccessDenied("You can only remove your own reaction");
        }

        blockGuard.assertNotBlocked(userId, message.getSenderId());

        message.setReaction(null);
        messageRepository.save(message);
    }
}
