package com.example.fauna.partner.repository;

import com.example.fauna.partner.model.entity.PetSwipe;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PetSwipeRepository extends JpaRepository<PetSwipe, UUID> {

    Optional<PetSwipe> findByFromPetIdAndToPetId(UUID fromPetId, UUID toPetId);

    boolean existsByFromPetIdAndToPetIdAndLikedTrue(UUID fromPetId, UUID toPetId);
}
