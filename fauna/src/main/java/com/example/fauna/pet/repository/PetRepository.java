package com.example.fauna.pet.repository;

import com.example.fauna.pet.model.entity.Pet;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface PetRepository extends JpaRepository<Pet, UUID> {
    @Query("SELECT p FROM Pet p WHERE p.userId = :userId ORDER BY p.createdAt ASC, p.petId ASC")
    List<Pet> findByUserId(@Param("userId") UUID userId);

    long countByUserId(UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Pet p WHERE p.petId IN :petIds ORDER BY p.petId")
    List<Pet> findAllByIdForUpdate(@Param("petIds") Collection<UUID> petIds);

    @Modifying
    @Query("UPDATE Pet p SET p.deletedAt = :now WHERE p.userId = :userId AND p.deletedAt IS NULL")
    void softDeleteByUser(@Param("userId") UUID userId, @Param("now") Instant now);

    @Query(value = "SELECT COUNT(*) > 0 FROM pets_pictures_media_ids WHERE picture_media_id = :mediaId", nativeQuery = true)
    boolean existsByPictureMediaId(@Param("mediaId") UUID mediaId);

    @Query(value = "SELECT COUNT(*) > 0 FROM pets_vaccines_media_ids WHERE vaccine_media_id = :mediaId", nativeQuery = true)
    boolean existsByVaccineMediaId(@Param("mediaId") UUID mediaId);

    /**
     * One page of ranked partner candidate ids. Eligible = single (no active match) live pets
     * matching species/gender/location rules. Score: proximity + same-breed + age + description overlap.
     */
    @Query(value = """
            SELECT ranked.pet_id
            FROM (
                SELECT p.pet_id AS pet_id,
                       p.breed AS breed,
                       p.date_of_birth AS date_of_birth,
                       p.description AS description,
                       (6371 * acos(
                            LEAST(1, GREATEST(-1,
                                cos(radians(:viewerLat)) * cos(radians(u.latitude))
                                  * cos(radians(u.longitude) - radians(:viewerLng))
                                + sin(radians(:viewerLat)) * sin(radians(u.latitude))
                            ))
                       )) AS distance_km
                FROM pets p
                JOIN users u ON u.user_id = p.user_id AND u.deleted_at IS NULL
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
                + CASE WHEN ranked.description IS NULL OR :viewerDescription IS NULL THEN 0
                       ELSE 10 * word_similarity(lower(ranked.description), lower(:viewerDescription)) END
            ) DESC, ranked.pet_id
            LIMIT :limit OFFSET :offset
            """, nativeQuery = true)
    List<UUID> findRankedPartnerCandidateIds(
            @Param("viewerPetId") UUID viewerPetId,
            @Param("viewerUserId") UUID viewerUserId,
            @Param("species") String species,
            @Param("gender") String gender,
            @Param("breed") String breed,
            @Param("viewerLat") double viewerLat,
            @Param("viewerLng") double viewerLng,
            @Param("viewerAgeYears") int viewerAgeYears,
            @Param("maxKm") int maxKm,
            @Param("viewerDescription") String viewerDescription,
            @Param("limit") int limit,
            @Param("offset") int offset);

    /** Count of eligible partner candidates for the same filters as {@link #findRankedPartnerCandidateIds}. */
    @Query(value = """
            SELECT COUNT(*)
            FROM (
                SELECT p.pet_id AS pet_id,
                       (6371 * acos(
                            LEAST(1, GREATEST(-1,
                                cos(radians(:viewerLat)) * cos(radians(u.latitude))
                                  * cos(radians(u.longitude) - radians(:viewerLng))
                                + sin(radians(:viewerLat)) * sin(radians(u.latitude))
                            ))
                       )) AS distance_km
                FROM pets p
                JOIN users u ON u.user_id = p.user_id AND u.deleted_at IS NULL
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
            """, nativeQuery = true)
    long countRankedPartnerCandidates(
            @Param("viewerPetId") UUID viewerPetId,
            @Param("viewerUserId") UUID viewerUserId,
            @Param("species") String species,
            @Param("gender") String gender,
            @Param("viewerLat") double viewerLat,
            @Param("viewerLng") double viewerLng,
            @Param("maxKm") int maxKm);
}
