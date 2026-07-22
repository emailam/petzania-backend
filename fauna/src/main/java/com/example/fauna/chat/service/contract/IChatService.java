package com.example.fauna.chat.service.contract;


import com.example.fauna.chat.model.dto.UpdateUserChatDTO;
import com.example.fauna.chat.model.dto.UserChatDTO;
import com.example.fauna.chat.model.dto.ChatDTO;
import com.example.fauna.chat.model.dto.ChatSyncDTO;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface IChatService {
    ChatDTO createChatIfNotExists(UUID user1Id, UUID user2Id);

    List<ChatDTO> getChatsForUser(UUID userId);

    boolean hasUnreadChats(UUID userId);

    Instant latestChatTimestamp(UUID userId);

    ChatSyncDTO getChatSync(UUID userId, Instant since, boolean hasNew, Instant now);

    UserChatDTO partialUpdateUserChat(UUID chatId, UUID userId, UpdateUserChatDTO updateUserChatDTO);

    ChatDTO getChatById(UUID chatId, UUID userId);

    void deleteUserChatById(UUID userChatId, UUID userId);

    UserChatDTO getUserChatById(UUID chatId, UUID userId);
}
