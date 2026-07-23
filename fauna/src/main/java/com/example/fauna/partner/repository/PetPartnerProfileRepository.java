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
     * Ranked suggestions for a viewer pet. Hard filters: same species, opposite gender, different
     * owner, real location (not 0,0), within maxKm, no active match on either pet, no pending
     * request either direction involving the viewer pet, no block either direction.
     * Partner profile is optional (LEFT JOIN) — bio scores when present.
     *
     * Score: proximity (cap 100km) + same-breed (20) + age closeness (15) + bio overlap (up to 10,
     * via pg_trgm word_similarity).
     */
    @Query(value = """
            SELECT ranked.pet_id
            FROM (
                SELECT p.pet_id AS pet_id,
                       p.breed AS breed,
                       p.date_of_birth AS date_of_birth,
                       pp.bio AS bio,
                       (6371 * acos(
                            LEAST(1, GREATEST(-1,
                                cos(radians(:viewerLat)) * cos(radians(u.latitude))
                                  * cos(radians(u.longitude) - radians(:viewerLng))
                                + sin(radians(:viewerLat)) * sin(radians(u.latitude))
                            ))
                       )) AS distance_km
                FROM pets p
                JOIN users u ON u.user_id = p.user_id AND u.deleted_at IS NULL
                LEFT JOIN pet_partner_profiles pp ON pp.pet_id = p.pet_id AND pp.deleted_at IS NULL
                WHERE p.deleted_at IS NULL
                  AND p.species = :species
                  AND p.gender <> :gender
                  AND p.user_id <> :viewerUserId
                  AND NOT (u.latitude = 0 AND u.longitude = 0)
                  AND NOT EXISTS (
                        SELECT 1 FROM pet_matches m
                        WHERE m.ended_at IS NULL
                          AND (m.pet_a_id = :viewerPetId OR m.pet_b_id = :viewerPetId
                            OR m.pet_a_id = p.pet_id OR m.pet_b_id = p.pet_id))
                  AND NOT EXISTS (
                        SELECT 1 FROM pet_partner_requests r
                        WHERE r.status = 'PENDING'
                          AND ((r.from_pet_id = :viewerPetId AND r.to_pet_id = p.pet_id)
                            OR (r.from_pet_id = p.pet_id AND r.to_pet_id = :viewerPetId)))
                  AND NOT EXISTS (
                        SELECT 1 FROM blocks b
                        WHERE b.deleted_at IS NULL
                          AND ((b.blocker_id = :viewerUserId AND b.blocked_id = p.user_id)
                            OR (b.blocker_id = p.user_id AND b.blocked_id = :viewerUserId)))
            ) ranked
            WHERE ranked.distance_km <= :maxKm
            ORDER BY (
                GREATEST(0, 100 - ranked.distance_km)
                + CASE WHEN lower(ranked.breed) = lower(:breed) THEN 20 ELSE 0 END
                + GREATEST(0, 15 - ABS(EXTRACT(YEAR FROM age(ranked.date_of_birth)) - :viewerAgeYears))
                + CASE WHEN ranked.bio IS NULL OR :viewerBio IS NULL THEN 0
                       ELSE 10 * word_similarity(lower(ranked.bio), lower(:viewerBio)) END
            ) DESC, ranked.pet_id
            """, nativeQuery = true)
    List<UUID> findRankedCandidateIds(
            @Param("viewerPetId") UUID viewerPetId,
            @Param("viewerUserId") UUID viewerUserId,
            @Param("species") String species,
            @Param("gender") String gender,
            @Param("breed") String breed,
            @Param("viewerLat") double viewerLat,
            @Param("viewerLng") double viewerLng,
            @Param("viewerAgeYears") int viewerAgeYears,
            @Param("maxKm") int maxKm,
            @Param("viewerBio") String viewerBio);

    List<PetPartnerProfile> findByPetIdIn(java.util.Collection<UUID> petIds);
}
