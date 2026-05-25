package com.example.fauna.service.friends_and_chats;


import com.example.fauna.model.dto.chat.ChatDTO;
import com.example.fauna.model.dto.chat.UpdateUserChatDTO;
import com.example.fauna.model.dto.chat.UserChatDTO;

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
