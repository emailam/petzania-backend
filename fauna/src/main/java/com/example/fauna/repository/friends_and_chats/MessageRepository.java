package com.example.fauna.repository.friends_and_chats;

import com.example.fauna.model.entity.friends_and_chats.Message;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, UUID> {
    Page<Message> findByChatId(UUID chatId, Pageable pageable);

    @Modifying
    @Query("UPDATE Message m SET m.deletedAt = :now WHERE m.chatId IN " +
            "(SELECT c.chatId FROM Chat c WHERE c.user1Id = :userId OR c.user2Id = :userId) AND m.deletedAt IS NULL")
    void softDeleteByChatParticipant(@Param("userId") UUID userId, @Param("now") Instant now);

    boolean existsByMediaId(UUID mediaId);
}
