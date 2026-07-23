package com.example.fauna.chat.repository;

import com.example.fauna.chat.model.entity.UserChat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserChatRepository extends JpaRepository<UserChat, UUID> {
    Optional<UserChat> findByChatIdAndUserId(UUID chatId, UUID userId);

    @Query("""
            SELECT uc FROM UserChat uc JOIN Chat c ON uc.chatId = c.chatId
            WHERE uc.userId = :userId
            ORDER BY uc.pinned DESC, c.lastMessageTimestamp DESC
            """)
    List<UserChat> findByUserId(@Param("userId") UUID userId);

    boolean existsByChatIdAndUserId(UUID chatId, UUID userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE UserChat uc SET uc.updatedAt = :now WHERE uc.chatId = :chatId")
    void touchUserChatsByChatId(@Param("chatId") UUID chatId, @Param("now") Instant now);

    @Modifying
    @Query("UPDATE UserChat uc SET uc.deletedAt = :now WHERE uc.chatId IN " +
            "(SELECT c.chatId FROM Chat c WHERE c.user1Id = :userId OR c.user2Id = :userId) AND uc.deletedAt IS NULL")
    void softDeleteByChatParticipant(@Param("userId") UUID userId, @Param("now") Instant now);
}
