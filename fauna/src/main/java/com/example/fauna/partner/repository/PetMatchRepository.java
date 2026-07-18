package com.example.fauna.partner.repository;

import com.example.fauna.partner.model.entity.PetMatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PetMatchRepository extends JpaRepository<PetMatch, UUID> {

    Optional<PetMatch> findByPetAIdAndPetBId(UUID petAId, UUID petBId);

    @Query("SELECT m FROM PetMatch m WHERE m.petAId = :petId OR m.petBId = :petId")
    List<PetMatch> findByPet(@Param("petId") UUID petId);
}
