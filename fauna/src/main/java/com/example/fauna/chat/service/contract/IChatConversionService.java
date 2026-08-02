package com.example.fauna.chat.service.contract;

import com.example.fauna.chat.model.dto.ChatDTO;
import com.example.fauna.chat.model.entity.Chat;

public interface IChatConversionService {
    ChatDTO mapToChatDTO(Chat chat);
}
