package com.example.fauna.partner.repository;

import com.example.fauna.partner.model.entity.PetMatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PetMatchRepository extends JpaRepository<PetMatch, UUID> {

    /**
     * Ends every active match that either side of the given pets participates in. Used on
     * soft-delete so the surviving partner is no longer stuck as "already matched".
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE PetMatch m SET m.endedAt = :now
            WHERE m.endedAt IS NULL
              AND (m.petAId IN :petIds OR m.petBId IN :petIds)
            """)
    int endActiveMatchesForPets(@Param("petIds") Collection<UUID> petIds, @Param("now") Instant now);

    @Query("""
            SELECT m FROM PetMatch m
            WHERE m.endedAt IS NULL
              AND (m.petAId = :petId OR m.petBId = :petId)
            """)
    List<PetMatch> findActiveByPet(@Param("petId") UUID petId);

    @Query("""
            SELECT CASE WHEN COUNT(m) > 0 THEN true ELSE false END FROM PetMatch m
            WHERE m.endedAt IS NULL
              AND (m.petAId = :petId OR m.petBId = :petId)
            """)
    boolean existsActiveByPet(@Param("petId") UUID petId);

    @Query("""
            SELECT m FROM PetMatch m
            WHERE m.endedAt IS NULL
              AND m.petAId = :petAId AND m.petBId = :petBId
            """)
    Optional<PetMatch> findActiveByPetAIdAndPetBId(@Param("petAId") UUID petAId, @Param("petBId") UUID petBId);
}
