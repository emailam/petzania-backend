package com.example.fauna.chat.service.contract;

import com.example.fauna.chat.model.dto.ChatDTO;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.user.model.entity.User;

import java.util.UUID;

public interface IChatConversionService {
    ChatDTO mapToChatDTO(Chat chat,
                         UUID currentUserId,
                         User otherUser,
                         Message lastMessage,
                         String otherUserImageUrl,
                         boolean otherUserOnline);
}
