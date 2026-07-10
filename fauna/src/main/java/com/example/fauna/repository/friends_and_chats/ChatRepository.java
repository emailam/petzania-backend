package com.example.fauna.repository.friends_and_chats;

import com.example.fauna.model.entity.friends_and_chats.Chat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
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

    // Used by the user-deletion cascade (a chat is removed when either participant leaves).
    @Modifying
    @Query("UPDATE Chat c SET c.deletedAt = :now WHERE (c.user1Id = :userId OR c.user2Id = :userId) AND c.deletedAt IS NULL")
    void softDeleteByParticipant(@Param("userId") UUID userId, @Param("now") Instant now);
}
