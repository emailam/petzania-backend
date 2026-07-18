package com.example.fauna.partner.repository;

import com.example.fauna.partner.model.entity.PetPartnerProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PetPartnerProfileRepository extends JpaRepository<PetPartnerProfile, UUID> {

    Optional<PetPartnerProfile> findByPetId(UUID petId);

    boolean existsByPetIdAndActiveTrue(UUID petId);

    /**
     * Ranked matchmaking feed for a viewer pet. Returns candidate pet ids ordered by a
     * composite score (highest first, pet_id as stable tiebreak).
     *
     * Hard filters: candidate has an active partner profile, same species, opposite gender,
     * different owner, not already swiped by the viewer pet, not already matched, no block
     * either direction.
     *
     * Score weights (tunable knobs):
     *   proximity cap = 100 (km), same-breed bonus = 20, age weight = 15, likes-you boost = 50.
     * Proximity uses the Haversine great-circle distance; owners with an unset location (0,0)
     * naturally score ~0 on proximity and fall back to breed/age.
     */
    @Query(value = """
            SELECT p.pet_id
            FROM pet_partner_profiles pp
            JOIN pets p ON p.pet_id = pp.pet_id AND p.deleted_at IS NULL
            JOIN users u ON u.user_id = p.user_id AND u.deleted_at IS NULL
            WHERE pp.active = TRUE
              AND pp.deleted_at IS NULL
              AND p.species = :species
              AND p.gender <> :gender
              AND p.user_id <> :viewerUserId
              AND NOT EXISTS (
                    SELECT 1 FROM pet_swipes s
                    WHERE s.from_pet_id = :viewerPetId AND s.to_pet_id = p.pet_id)
              AND NOT EXISTS (
                    SELECT 1 FROM pet_matches m
                    WHERE m.deleted_at IS NULL
                      AND ((m.pet_a_id = :viewerPetId AND m.pet_b_id = p.pet_id)
                        OR (m.pet_a_id = p.pet_id AND m.pet_b_id = :viewerPetId)))
              AND NOT EXISTS (
                    SELECT 1 FROM blocks b
                    WHERE b.deleted_at IS NULL
                      AND ((b.blocker_id = :viewerUserId AND b.blocked_id = p.user_id)
                        OR (b.blocker_id = p.user_id AND b.blocked_id = :viewerUserId)))
            ORDER BY (
                GREATEST(0, 100 - (
                    6371 * acos(
                        LEAST(1, GREATEST(-1,
                            cos(radians(:viewerLat)) * cos(radians(u.latitude))
                              * cos(radians(u.longitude) - radians(:viewerLng))
                            + sin(radians(:viewerLat)) * sin(radians(u.latitude))
                        ))
                    )
                ))
                + CASE WHEN lower(p.breed) = lower(:breed) THEN 20 ELSE 0 END
                + GREATEST(0, 15 - ABS(EXTRACT(YEAR FROM age(p.date_of_birth)) - :viewerAgeYears))
                + CASE WHEN EXISTS (
                        SELECT 1 FROM pet_swipes s2
                        WHERE s2.from_pet_id = p.pet_id AND s2.to_pet_id = :viewerPetId AND s2.liked = TRUE)
                    THEN 50 ELSE 0 END
            ) DESC, p.pet_id
            """, nativeQuery = true)
    List<UUID> findRankedCandidateIds(
            @Param("viewerPetId") UUID viewerPetId,
            @Param("viewerUserId") UUID viewerUserId,
            @Param("species") String species,
            @Param("gender") String gender,
            @Param("breed") String breed,
            @Param("viewerLat") double viewerLat,
            @Param("viewerLng") double viewerLng,
            @Param("viewerAgeYears") int viewerAgeYears);
}
