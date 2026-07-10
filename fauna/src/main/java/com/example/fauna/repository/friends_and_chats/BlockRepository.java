package com.example.fauna.repository.friends_and_chats;

import com.example.fauna.model.entity.friends_and_chats.Block;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BlockRepository extends JpaRepository<Block, UUID> {
    boolean existsByBlockerIdAndBlockedId(UUID blockerId, UUID blockedId);
    void deleteByBlockerIdAndBlockedId(UUID blockerId, UUID blockedId);
    Optional<Block> findByBlockerIdAndBlockedId(UUID blockerId, UUID blockedId);
    List<Block> findByBlockerId(UUID blockerId);
    List<Block> findByBlockedId(UUID blockedId);
    Page<Block> findByBlockerId(UUID blockerId, Pageable pageable);
    int countByBlockerId(UUID blockerId);

    @Query(value = "SELECT EXISTS(SELECT 1 FROM blocks WHERE blocker_id = :blockerId AND blocked_id = :blockedId)", nativeQuery = true)
    boolean existsIncludingDeleted(@Param("blockerId") UUID blockerId, @Param("blockedId") UUID blockedId);

    @Modifying
    @Query(value = "UPDATE blocks SET deleted_at = NULL WHERE blocker_id = :blockerId AND blocked_id = :blockedId", nativeQuery = true)
    void restore(@Param("blockerId") UUID blockerId, @Param("blockedId") UUID blockedId);

    @Modifying
    @Query("UPDATE Block b SET b.deletedAt = :now WHERE (b.blockerId = :userId OR b.blockedId = :userId) AND b.deletedAt IS NULL")
    void softDeleteByUser(@Param("userId") UUID userId, @Param("now") Instant now);
}
