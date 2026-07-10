package com.example.fauna.repository.friends_and_chats;

import com.example.fauna.model.entity.friends_and_chats.MessageReaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface MessageReactionRepository extends JpaRepository<MessageReaction, UUID> {

    Optional<MessageReaction> findByMessageId(UUID messageId);

    @Query(value = "SELECT EXISTS(SELECT 1 FROM message_reactions WHERE message_id = :messageId)", nativeQuery = true)
    boolean existsIncludingDeleted(@Param("messageId") UUID messageId);

    @Modifying
    @Query(value = """
            UPDATE message_reactions
            SET deleted_at = NULL, reaction_type = :reactionType, user_id = :userId
            WHERE message_id = :messageId
            """, nativeQuery = true)
    void restoreReaction(
            @Param("messageId") UUID messageId,
            @Param("userId") UUID userId,
            @Param("reactionType") String reactionType);

    @Modifying
    @Query("UPDATE MessageReaction r SET r.deletedAt = :now WHERE r.messageId IN " +
            "(SELECT m.messageId FROM Message m WHERE m.chatId IN " +
            "(SELECT c.chatId FROM Chat c WHERE c.user1Id = :userId OR c.user2Id = :userId)) AND r.deletedAt IS NULL")
    void softDeleteByChatParticipant(@Param("userId") UUID userId, @Param("now") Instant now);
}
