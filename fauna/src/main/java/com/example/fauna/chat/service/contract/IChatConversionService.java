package com.example.fauna.chat.service.contract;

import com.example.fauna.chat.model.dto.UserChatDTO;
import com.example.fauna.chat.model.dto.ChatDTO;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.UserChat;

public interface IChatConversionService {
    ChatDTO mapToChatDTO(Chat chat);

    UserChatDTO mapToUserChatDTO(UserChat userChat);
}
