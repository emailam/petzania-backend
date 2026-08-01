package com.example.fauna.activity.repository;

import com.example.fauna.activity.model.entity.ActivityReaction;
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

public interface ActivityReactionRepository extends JpaRepository<ActivityReaction, UUID> {

    Optional<ActivityReaction> findByActivityIdAndUserId(UUID activityId, UUID userId);

    List<ActivityReaction> findByActivityIdIn(Collection<UUID> activityIds);

    @Query("""
            SELECT r.reactionType, COUNT(r) FROM ActivityReaction r
            WHERE r.activityId = :activityId
            GROUP BY r.reactionType
            """)
    List<Object[]> countByActivityIdGrouped(@Param("activityId") UUID activityId);

    @Query(value = """
            SELECT r.* FROM activity_reactions r
            JOIN users u ON u.user_id = r.user_id AND u.deleted_at IS NULL
            WHERE r.activity_id = :activityId
              AND r.deleted_at IS NULL
              AND NOT EXISTS (
                    SELECT 1 FROM blocks b
                    WHERE b.deleted_at IS NULL
                      AND ((b.blocker_id = :viewerId AND b.blocked_id = r.user_id)
                        OR (b.blocker_id = r.user_id AND b.blocked_id = :viewerId)))
            ORDER BY CASE WHEN EXISTS (
                    SELECT 1 FROM follows f
                    WHERE f.deleted_at IS NULL
                      AND f.follower_id = :viewerId
                      AND f.followed_id = r.user_id
                ) THEN 0 ELSE 1 END,
                r.created_at DESC
            """,
            countQuery = """
            SELECT COUNT(*) FROM activity_reactions r
            JOIN users u ON u.user_id = r.user_id AND u.deleted_at IS NULL
            WHERE r.activity_id = :activityId
              AND r.deleted_at IS NULL
              AND NOT EXISTS (
                    SELECT 1 FROM blocks b
                    WHERE b.deleted_at IS NULL
                      AND ((b.blocker_id = :viewerId AND b.blocked_id = r.user_id)
                        OR (b.blocker_id = r.user_id AND b.blocked_id = :viewerId)))
            """,
            nativeQuery = true)
    Page<ActivityReaction> findReactorsForViewer(
            @Param("activityId") UUID activityId,
            @Param("viewerId") UUID viewerId,
            Pageable pageable);

    @Query(value = "SELECT EXISTS(SELECT 1 FROM activity_reactions WHERE activity_id = :activityId AND user_id = :userId)", nativeQuery = true)
    boolean existsIncludingDeleted(@Param("activityId") UUID activityId, @Param("userId") UUID userId);

    @Modifying
    @Query(value = """
            UPDATE activity_reactions
            SET deleted_at = NULL, reaction_type = :reactionType, created_at = now()
            WHERE activity_id = :activityId AND user_id = :userId
            """, nativeQuery = true)
    void restore(@Param("activityId") UUID activityId,
                 @Param("userId") UUID userId,
                 @Param("reactionType") String reactionType);

    @Modifying
    @Query("UPDATE ActivityReaction r SET r.deletedAt = :now WHERE r.userId = :userId AND r.deletedAt IS NULL")
    void softDeleteByUser(@Param("userId") UUID userId, @Param("now") Instant now);

    @Modifying
    @Query("""
            UPDATE ActivityReaction r SET r.deletedAt = :now
            WHERE r.deletedAt IS NULL AND r.activityId = :activityId
            """)
    void softDeleteByActivityId(@Param("activityId") UUID activityId, @Param("now") Instant now);

    @Modifying
    @Query("""
            UPDATE ActivityReaction r SET r.deletedAt = :now
            WHERE r.deletedAt IS NULL
              AND r.activityId IN (SELECT a.id FROM Activity a WHERE a.authorId = :userId)
            """)
    void softDeleteOnActivitiesByAuthor(@Param("userId") UUID userId, @Param("now") Instant now);

    @Modifying
    @Query("""
            UPDATE ActivityReaction r SET r.deletedAt = :now
            WHERE r.deletedAt IS NULL
              AND r.activityId IN (
                    SELECT a.id FROM Activity a
                    WHERE a.subjectPetId = :petId OR a.partnerPetId = :petId
              )
            """)
    void softDeleteOnActivitiesReferencingPet(@Param("petId") UUID petId, @Param("now") Instant now);
}
