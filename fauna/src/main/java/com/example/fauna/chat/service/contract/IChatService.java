package com.example.fauna._chat.service.contract;


import com.example.fauna._chat.model.dto.UpdateUserChatDTO;
import com.example.fauna._chat.model.dto.UserChatDTO;
import com.example.fauna._chat.model.dto.ChatDTO;

import java.util.List;
import java.util.UUID;

public interface IChatService {
    ChatDTO createChatIfNotExists(UUID user1Id, UUID user2Id);

    List<ChatDTO> getChatsForUser(UUID userId);

    UserChatDTO partialUpdateUserChat(UUID chatId, UUID userId, UpdateUserChatDTO updateUserChatDTO);

    ChatDTO getChatById(UUID chatId, UUID userId);

    void deleteUserChatById(UUID userChatId, UUID userId);

    UserChatDTO getUserChatById(UUID chatId, UUID userId);
}
