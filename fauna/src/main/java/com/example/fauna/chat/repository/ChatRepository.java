package com.example.fauna.chat.repository;

import com.example.fauna.chat.model.entity.Chat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChatRepository extends JpaRepository<Chat, UUID> {

    Optional<Chat> findByUser1IdAndUser2Id(UUID user1Id, UUID user2Id);

    default Optional<Chat> findByUsers(UUID user1Id, UUID user2Id) {
        Optional<Chat> chat = findByUser1IdAndUser2Id(user1Id, user2Id);
        if (chat.isEmpty()) {
            chat = findByUser1IdAndUser2Id(user2Id, user1Id);
        }
        return chat;
    }

    @Query("""
            SELECT c FROM Chat c
            WHERE c.user1Id = :userId OR c.user2Id = :userId
            ORDER BY c.lastMessageTimestamp DESC, c.chatId DESC
            """)
    List<Chat> findAllByParticipant(@Param("userId") UUID userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            INSERT INTO chats (chat_id, user1_id, user2_id, created_at, last_message_timestamp)
            VALUES (:chatId, :user1Id, :user2Id, :now, :now)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("chatId") UUID chatId,
                       @Param("user1Id") UUID user1Id,
                       @Param("user2Id") UUID user2Id,
                       @Param("now") Instant now);

    // Used by the user-deletion cascade (a chat is removed when either participant leaves).
    @Modifying
    @Query("UPDATE Chat c SET c.deletedAt = :now WHERE (c.user1Id = :userId OR c.user2Id = :userId) AND c.deletedAt IS NULL")
    void softDeleteByParticipant(@Param("userId") UUID userId, @Param("now") Instant now);
}
