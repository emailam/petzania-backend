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

    Optional<Message> findFirstByChatIdOrderBySentAtDescMessageIdDesc(UUID chatId);

    @Query(value = """
            SELECT EXISTS (
                SELECT 1
                FROM messages m
                JOIN chats c ON c.chat_id = m.chat_id
                WHERE (c.user1_id = :userId OR c.user2_id = :userId)
                  AND c.deleted_at IS NULL
                  AND m.sender_id <> :userId
                  AND m.status = 'SENT'
                  AND m.deleted_at IS NULL
            )
            """, nativeQuery = true)
    boolean existsUnreadMessageForUser(@Param("userId") UUID userId);

    @Modifying
    @Query("UPDATE Message m SET m.deletedAt = :now WHERE m.chatId IN " +
            "(SELECT c.chatId FROM Chat c WHERE c.user1Id = :userId OR c.user2Id = :userId) AND m.deletedAt IS NULL")
    void softDeleteByChatParticipant(@Param("userId") UUID userId, @Param("now") Instant now);

    @Modifying
    @Query("UPDATE Message m SET m.deletedAt = :now WHERE m.chatId = :chatId AND m.deletedAt IS NULL")
    void softDeleteByChatId(@Param("chatId") UUID chatId, @Param("now") Instant now);

    boolean existsByMediaId(UUID mediaId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Message m SET m.updatedAt = :now WHERE m.messageId = :messageId")
    void touchMessage(@Param("messageId") UUID messageId, @Param("now") Instant now);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE messages
            SET status = 'READ', updated_at = :now
            WHERE chat_id = :chatId
              AND sender_id <> :readerId
              AND deleted_at IS NULL
              AND status = 'SENT'
              AND (sent_at < :upToSentAt
                   OR (sent_at = :upToSentAt AND message_id <= :upToMessageId))
            """, nativeQuery = true)
    int markIncomingReadThrough(@Param("chatId") UUID chatId,
                                @Param("readerId") UUID readerId,
                                @Param("upToSentAt") Instant upToSentAt,
                                @Param("upToMessageId") UUID upToMessageId,
                                @Param("now") Instant now);

    // One latest (non-deleted) message per chat in a single round trip (avoids N+1 in chat list).
    @Query(value = "SELECT DISTINCT ON (chat_id) * FROM messages "
            + "WHERE chat_id IN (:chatIds) AND deleted_at IS NULL "
            + "ORDER BY chat_id, sent_at DESC, message_id DESC", nativeQuery = true)
    List<Message> findLatestMessagesForChats(@Param("chatIds") Collection<UUID> chatIds);

    Optional<Message> findByChatIdAndSenderIdAndClientMessageId(
            UUID chatId, UUID senderId, UUID clientMessageId);
}
