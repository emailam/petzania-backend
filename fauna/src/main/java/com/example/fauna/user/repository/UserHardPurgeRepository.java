package com.example.fauna.user.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Raw database operations for permanently removing expired soft-deleted users.
 * JdbcTemplate is intentional: Hibernate hides soft-deleted rows through
 * {@code @SQLRestriction}.
 */
@Repository
@RequiredArgsConstructor
public class UserHardPurgeRepository {

    private final JdbcTemplate jdbcTemplate;

    public List<UUID> findEligibleUserIds(Instant cutoff, UUID afterUserId, int limit) {
        if (afterUserId == null) {
            return jdbcTemplate.query(
                    """
                    SELECT user_id
                    FROM users
                    WHERE deleted_at IS NOT NULL
                      AND deleted_at <= ?
                    ORDER BY user_id
                    LIMIT ?
                    """,
                    (resultSet, rowNumber) -> resultSet.getObject("user_id", UUID.class),
                    Timestamp.from(cutoff), limit);
        }

        return jdbcTemplate.query(
                """
                SELECT user_id
                FROM users
                WHERE deleted_at IS NOT NULL
                  AND deleted_at <= ?
                  AND user_id > ?
                ORDER BY user_id
                LIMIT ?
                """,
                (resultSet, rowNumber) -> resultSet.getObject("user_id", UUID.class),
                Timestamp.from(cutoff), afterUserId, limit);
    }

    public boolean lockIfEligible(UUID userId, Instant cutoff) {
        List<UUID> locked = jdbcTemplate.query(
                """
                SELECT user_id
                FROM users
                WHERE user_id = ?
                  AND deleted_at IS NOT NULL
                  AND deleted_at <= ?
                FOR UPDATE
                """,
                (resultSet, rowNumber) -> resultSet.getObject("user_id", UUID.class),
                userId, Timestamp.from(cutoff));
        return !locked.isEmpty();
    }

    public void deleteRelatedData(UUID userId) {
        deleteNotifications(userId); // notifications
        deleteActivities(userId); // activity_reactions, activities
        deletePartnerData(userId); // pet_partner_requests, pet_matches
        deleteChatData(userId); // messages, chats
        deleteSocialData(userId); // follows, blocks
        deletePetAndMediaData(userId); // pets_pictures_media_ids, pets_vaccines_media_ids, pets, media
    }

    public int deleteEligibleUser(UUID userId, Instant cutoff) {
        return jdbcTemplate.update(
                """
                DELETE FROM users
                WHERE user_id = ?
                  AND deleted_at IS NOT NULL
                  AND deleted_at <= ?
                """,
                userId, Timestamp.from(cutoff));
    }

    private void deleteNotifications(UUID userId) {
        jdbcTemplate.update(
                """
                DELETE FROM notifications
                WHERE recipient_id = ?
                   OR initiator_id = ?
                   OR payload->>'petId' IN (
                        SELECT CAST(pet_id AS text)
                        FROM pets
                        WHERE user_id = ?
                   )
                   OR payload->>'activityId' IN (
                        SELECT CAST(id AS text)
                        FROM activities
                        WHERE author_id = ? OR partner_owner_id = ?
                   )
                """,
                userId, userId, userId, userId, userId);
    }

    private void deleteActivities(UUID userId) {
        jdbcTemplate.update(
                """
                DELETE FROM activity_reactions
                WHERE user_id = ?
                   OR activity_id IN (
                        SELECT id
                        FROM activities
                        WHERE author_id = ? OR partner_owner_id = ?
                   )
                """,
                userId, userId, userId);

        jdbcTemplate.update(
                "DELETE FROM activities WHERE author_id = ? OR partner_owner_id = ?",
                userId, userId);
    }

    private void deletePartnerData(UUID userId) {
        jdbcTemplate.update(
                "DELETE FROM pet_partner_requests WHERE from_owner_id = ? OR to_owner_id = ?",
                userId, userId);

        jdbcTemplate.update(
                """
                DELETE FROM pet_matches
                WHERE pet_a_id IN (SELECT pet_id FROM pets WHERE user_id = ?)
                   OR pet_b_id IN (SELECT pet_id FROM pets WHERE user_id = ?)
                """,
                userId, userId);
    }

    private void deleteChatData(UUID userId) {
        jdbcTemplate.update(
                """
                DELETE FROM messages
                WHERE sender_id = ?
                   OR chat_id IN (
                        SELECT chat_id
                        FROM chats
                        WHERE user1_id = ? OR user2_id = ?
                   )
                """,
                userId, userId, userId);

        jdbcTemplate.update(
                "DELETE FROM chats WHERE user1_id = ? OR user2_id = ?",
                userId, userId);
    }

    private void deleteSocialData(UUID userId) {
        jdbcTemplate.update(
                "DELETE FROM follows WHERE follower_id = ? OR followed_id = ?",
                userId, userId);
        jdbcTemplate.update(
                "DELETE FROM blocks WHERE blocker_id = ? OR blocked_id = ?",
                userId, userId);
    }

    private void deletePetAndMediaData(UUID userId) {
        jdbcTemplate.update(
                """
                DELETE FROM pets_pictures_media_ids
                WHERE pet_id IN (SELECT pet_id FROM pets WHERE user_id = ?)
                """,
                userId);

        jdbcTemplate.update(
                """
                DELETE FROM pets_vaccines_media_ids
                WHERE pet_id IN (SELECT pet_id FROM pets WHERE user_id = ?)
                """,
                userId);

        jdbcTemplate.update("DELETE FROM pets WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM media WHERE user_id = ?", userId);
    }
}
