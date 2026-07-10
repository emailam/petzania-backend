package com.example.fauna.repository.adoption_and_breeding;

import com.example.fauna.model.entity.adoption_and_breeding.PetPostReaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface PetPostReactionRepository extends JpaRepository<PetPostReaction, UUID> {

    @Query(value = """
            SELECT r.* FROM pet_post_reactions r
            LEFT JOIN follows f
                ON f.follower_id = :viewerId
                AND f.followed_id = r.user_id
                AND f.deleted_at IS NULL
            WHERE r.post_id = :postId
                AND r.deleted_at IS NULL
            ORDER BY CASE WHEN f.follower_id IS NOT NULL THEN 0 ELSE 1 END,
                     r.pet_post_reaction_id DESC
            """,
            countQuery = """
            SELECT COUNT(*) FROM pet_post_reactions r
            WHERE r.post_id = :postId AND r.deleted_at IS NULL
            """,
            nativeQuery = true)
    Page<PetPostReaction> findByPostIdForViewer(
            @Param("postId") UUID postId,
            @Param("viewerId") UUID viewerId,
            Pageable pageable);

    long countByPostId(UUID postId);

    Optional<PetPostReaction> findByPostIdAndUserId(UUID postId, UUID userId);

    @Query("SELECT r.postId FROM PetPostReaction r WHERE r.userId = :userId AND r.postId IN :postIds")
    Set<UUID> findPostIdsReactedByUser(@Param("userId") UUID userId, @Param("postIds") Collection<UUID> postIds);

    @Query(value = "SELECT EXISTS(SELECT 1 FROM pet_post_reactions WHERE post_id = :postId AND user_id = :userId)", nativeQuery = true)
    boolean existsByPostIdAndUserIdIncludingDeleted(@Param("postId") UUID postId, @Param("userId") UUID userId);

    @Modifying
    @Query(value = "UPDATE pet_post_reactions SET deleted_at = NULL WHERE post_id = :postId AND user_id = :userId", nativeQuery = true)
    void restoreReaction(@Param("postId") UUID postId, @Param("userId") UUID userId);

    @Modifying
    @Query("UPDATE PetPostReaction r SET r.deletedAt = :now WHERE r.userId = :userId AND r.deletedAt IS NULL")
    void softDeleteByUser(@Param("userId") UUID userId, @Param("now") Instant now);
}
