package com.example.fauna.chat.repository;

import com.example.fauna.chat.model.entity.Message;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, UUID> {
    Page<Message> findByChatId(UUID chatId, Pageable pageable);

    @Modifying
    @Query("UPDATE Message m SET m.deletedAt = :now WHERE m.chatId IN " +
            "(SELECT c.chatId FROM Chat c WHERE c.user1Id = :userId OR c.user2Id = :userId) AND m.deletedAt IS NULL")
    void softDeleteByChatParticipant(@Param("userId") UUID userId, @Param("now") Instant now);

    boolean existsByMediaId(UUID mediaId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Message m SET m.updatedAt = :now WHERE m.messageId = :messageId")
    void touchMessage(@Param("messageId") UUID messageId, @Param("now") Instant now);

    // One latest (non-deleted) message per chat in a single round trip (avoids N+1 in chat sync).
    @Query(value = "SELECT DISTINCT ON (chat_id) * FROM messages "
            + "WHERE chat_id IN (:chatIds) AND deleted_at IS NULL "
            + "ORDER BY chat_id, sent_at DESC", nativeQuery = true)
    List<Message> findLatestMessagesForChats(@Param("chatIds") Collection<UUID> chatIds);

    // Open-thread sync: bypasses @SQLRestriction so soft-deleted messages are still returned (client removes them).
    @Query(value = "SELECT * FROM messages WHERE chat_id = :chatId AND updated_at > :since "
            + "ORDER BY updated_at DESC LIMIT :limit", nativeQuery = true)
    List<Message> findChangedForSync(@Param("chatId") UUID chatId,
                                     @Param("since") Instant since,
                                     @Param("limit") int limit);

    @Query(value = "SELECT MAX(updated_at) FROM messages WHERE chat_id = :chatId", nativeQuery = true)
    Instant findMaxUpdatedAtForChat(@Param("chatId") UUID chatId);

    Optional<Message> findByChatIdAndSenderIdAndClientMessageId(
            UUID chatId, UUID senderId, UUID clientMessageId);
}
