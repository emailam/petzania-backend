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
     * Ranked suggestions for a viewer pet. Hard filters: active partner profile, same species,
     * opposite gender, different owner, no active match on either pet, no pending request either
     * direction involving the viewer pet, no block either direction.
     *
     * Score: proximity (cap 100km) + same-breed (20) + age closeness (15).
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
