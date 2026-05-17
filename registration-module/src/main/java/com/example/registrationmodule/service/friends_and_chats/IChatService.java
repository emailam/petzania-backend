package com.example.registrationmodule.service.friends_and_chats;


import com.example.registrationmodule.model.dto.chat.ChatDTO;
import com.example.registrationmodule.model.dto.chat.UpdateUserChatDTO;
import com.example.registrationmodule.model.dto.chat.UserChatDTO;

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
