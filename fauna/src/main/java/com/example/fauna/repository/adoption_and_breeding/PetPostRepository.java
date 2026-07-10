package com.example.fauna.repository.adoption_and_breeding;

import com.example.fauna.model.entity.adoption_and_breeding.PetPost;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface PetPostRepository extends JpaRepository<PetPost, UUID>, JpaSpecificationExecutor<PetPost> {

    // Used by the user-deletion cascade.
    @Modifying
    @Query("UPDATE PetPost p SET p.deletedAt = :now WHERE p.ownerId = :userId AND p.deletedAt IS NULL")
    void softDeleteByOwner(@Param("userId") UUID userId, @Param("now") Instant now);
}
