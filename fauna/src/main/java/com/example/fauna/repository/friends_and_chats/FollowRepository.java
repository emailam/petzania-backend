package com.example.fauna.repository.friends_and_chats;

import com.example.fauna.model.entity.friends_and_chats.Follow;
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
import java.util.Set;
import java.util.UUID;

public interface FollowRepository extends JpaRepository<Follow, UUID> {
    boolean existsByFollowerIdAndFollowedId(UUID followerId, UUID followedId);

    Optional<Follow> findByFollowerIdAndFollowedId(UUID followerId, UUID followedId);

    void deleteByFollowerIdAndFollowedId(UUID followerId, UUID followedId);

    @Query(value = "SELECT EXISTS(SELECT 1 FROM follows WHERE follower_id = :followerId AND followed_id = :followedId)", nativeQuery = true)
    boolean existsIncludingDeleted(@Param("followerId") UUID followerId, @Param("followedId") UUID followedId);

    @Modifying
    @Query(value = "UPDATE follows SET deleted_at = NULL WHERE follower_id = :followerId AND followed_id = :followedId", nativeQuery = true)
    void restore(@Param("followerId") UUID followerId, @Param("followedId") UUID followedId);

    @Modifying
    @Query("UPDATE Follow f SET f.deletedAt = :now WHERE (f.followerId = :userId OR f.followedId = :userId) AND f.deletedAt IS NULL")
    void softDeleteByUser(@Param("userId") UUID userId, @Param("now") Instant now);

    Page<Follow> findByFollowerId(UUID followerId, Pageable pageable);

    @Query("SELECT f.followedId FROM Follow f WHERE f.followerId = :followerUserId")
    List<UUID> findFollowedIdsByFollowerId(@Param("followerUserId") UUID followerUserId);

    @Query("SELECT f.followerId FROM Follow f WHERE f.followedId = :followedUserId")
    List<UUID> findFollowerIdsByFollowedId(@Param("followedUserId") UUID followedUserId);

    @Query("SELECT f.followedId FROM Follow f WHERE f.followerId = :followerId AND f.followedId IN :followedIds")
    Set<UUID> findFollowedIdsAmong(@Param("followerId") UUID followerId, @Param("followedIds") Collection<UUID> followedIds);

    Page<Follow> findByFollowedId(UUID followedId, Pageable pageable);

    int countByFollowerId(UUID followerId);

    int countByFollowedId(UUID followedId);
}
