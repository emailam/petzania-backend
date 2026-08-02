package com.example.fauna.chat.service.impl;

import com.example.fauna.chat.service.contract.IChatConversionService;
import com.example.fauna.chat.model.dto.ChatDTO;
import com.example.fauna.chat.model.entity.Chat;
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

}
