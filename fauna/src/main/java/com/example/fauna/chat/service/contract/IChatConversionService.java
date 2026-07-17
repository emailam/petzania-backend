package com.example.fauna._chat.service.contract;

import com.example.fauna._chat.model.dto.UserChatDTO;
import com.example.fauna._chat.model.dto.ChatDTO;
import com.example.fauna._chat.model.entity.Chat;
import com.example.fauna._chat.model.entity.UserChat;

public interface IChatConversionService {
    ChatDTO mapToChatDTO(Chat chat);

    UserChatDTO mapToUserChatDTO(UserChat userChat);
}
