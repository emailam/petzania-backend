package com.example.fauna._chat.service.impl;

import com.example.fauna._chat.service.contract.IChatConversionService;
import com.example.fauna._chat.model.dto.UserChatDTO;
import com.example.fauna._chat.model.dto.ChatDTO;
import com.example.fauna._chat.model.entity.Chat;
import com.example.fauna._chat.model.entity.UserChat;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
@Transactional
public class ChatConversionService implements IChatConversionService {

    @Override
    public ChatDTO mapToChatDTO(Chat chat) {
        if (chat == null) {
            return null;
        }

        return ChatDTO.builder()
                .chatId(chat.getChatId())
                .user1Id(chat.getUser1Id())
                .user2Id(chat.getUser2Id())
                .createdAt(chat.getCreatedAt())
                .lastMessageTimestamp(chat.getLastMessageTimestamp())
                .build();
    }

    @Override
    public UserChatDTO mapToUserChatDTO(UserChat userChat) {
        if (userChat == null)
            return null;

        return UserChatDTO.builder()
                .userChatId(userChat.getUserChatId())
                .chatId(userChat.getChatId())
                .userId(userChat.getUserId())
                .pinned(userChat.getPinned())
                .unread(userChat.getUnread())
                .muted(userChat.getMuted())

                .build();
    }
}
