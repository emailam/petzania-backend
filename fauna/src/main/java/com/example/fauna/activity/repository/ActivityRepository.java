package com.example.fauna.activity.repository;

import com.example.fauna.activity.model.entity.Activity;
import com.example.fauna.activity.model.enums.ActivityType;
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

public interface ActivityRepository extends JpaRepository<Activity, UUID> {

    Optional<Activity> findByAuthorIdAndTypeAndMatchId(UUID authorId, ActivityType type, UUID matchId);

    List<Activity> findByAuthorIdAndTypeAndMatchIdIn(UUID authorId, ActivityType type, Collection<UUID> matchIds);

    Optional<Activity> findByAuthorIdAndTypeAndSubjectPetId(UUID authorId, ActivityType type, UUID subjectPetId);

    @Query("""
            SELECT a FROM Activity a
            WHERE a.authorId IN :authorIds
              AND NOT EXISTS (
                    SELECT 1 FROM Block b
                    WHERE (b.blockerId = :viewerId AND b.blockedId = a.authorId)
                       OR (b.blockerId = a.authorId AND b.blockedId = :viewerId)
              )
            """)
    Page<Activity> findFeedForViewer(
            @Param("viewerId") UUID viewerId,
            @Param("authorIds") Collection<UUID> authorIds,
            Pageable pageable);

    @Modifying
    @Query("UPDATE Activity a SET a.deletedAt = :now WHERE a.authorId = :userId AND a.deletedAt IS NULL")
    void softDeleteByAuthor(@Param("userId") UUID userId, @Param("now") Instant now);

    @Modifying
    @Query("""
            UPDATE Activity a SET a.deletedAt = :now
            WHERE a.deletedAt IS NULL
              AND (a.subjectPetId = :petId OR a.partnerPetId = :petId)
            """)
    void softDeleteByReferencedPet(@Param("petId") UUID petId, @Param("now") Instant now);
}
