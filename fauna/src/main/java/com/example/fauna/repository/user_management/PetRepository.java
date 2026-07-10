package com.example.fauna.repository.user_management;

import com.example.fauna.model.entity.user_management.Pet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface PetRepository extends JpaRepository<Pet, UUID> {
    List<Pet> findByUserId(UUID userId);

    long countByUserId(UUID userId);

    @Modifying
    @Query("UPDATE Pet p SET p.deletedAt = :now WHERE p.userId = :userId AND p.deletedAt IS NULL")
    void softDeleteByUser(@Param("userId") UUID userId, @Param("now") Instant now);

    @Query(value = "SELECT COUNT(*) > 0 FROM pets_pictures_media_ids WHERE picture_media_id = :mediaId", nativeQuery = true)
    boolean existsByPictureMediaId(@Param("mediaId") UUID mediaId);

    @Query(value = "SELECT COUNT(*) > 0 FROM pets_vaccines_media_ids WHERE vaccine_media_id = :mediaId", nativeQuery = true)
    boolean existsByVaccineMediaId(@Param("mediaId") UUID mediaId);
}
