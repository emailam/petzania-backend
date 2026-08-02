package com.example.fauna.chat.service.contract;


import com.example.fauna.chat.model.dto.ChatDTO;

import java.util.List;
import java.util.UUID;

public interface IChatService {
    ChatDTO createChatIfNotExists(UUID user1Id, UUID user2Id);

    List<ChatDTO> getChatsForUser(UUID userId);

    ChatDTO getChatById(UUID chatId, UUID userId);

    void deleteChatById(UUID chatId, UUID userId);
}
