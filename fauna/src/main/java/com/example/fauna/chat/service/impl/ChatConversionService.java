package com.example.fauna.chat.service.impl;

import com.example.fauna.chat.service.contract.IChatConversionService;
import com.example.fauna.chat.model.dto.ChatDTO;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.user.model.entity.User;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class ChatConversionService implements IChatConversionService {

    @Override
    public ChatDTO mapToChatDTO(Chat chat,
                                UUID currentUserId,
                                User otherUser,
                                Message lastMessage,
                                String otherUserImageUrl,
                                boolean otherUserOnline) {
        if (chat == null) {
            return null;
        }

        return ChatDTO.builder()
                .chatId(chat.getChatId())
                .otherUserId(otherUser.getUserId())
                .otherUserName(displayName(otherUser))
                .otherUserImageUrl(otherUserImageUrl)
                .otherUserOnline(otherUserOnline)
                .lastMessageContent(lastMessage != null ? lastMessage.getContent() : null)
                .lastMessageTimestamp(lastMessage != null ? lastMessage.getSentAt() : null)
                .lastMessageStatus(lastMessage != null ? lastMessage.getStatus() : null)
                .lastMessageFromCurrentUser(lastMessage != null
                        && lastMessage.getSenderId().equals(currentUserId))
                .lastMessageFile(lastMessage != null && lastMessage.isFile())
                .build();
    }

    private String displayName(User user) {
        return user.getName() == null || user.getName().isBlank()
                ? user.getUsername()
                : user.getName();
    }
}
