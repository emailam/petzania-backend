package com.example.fauna.repository.adoption_and_breeding;

import com.example.fauna.model.entity.adoption_and_breeding.PetPostInterest;
import com.example.fauna.model.entity.adoption_and_breeding.PetPostInterestId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PetPostInterestRepository extends JpaRepository<PetPostInterest, PetPostInterestId> {

    Optional<PetPostInterest> findById(PetPostInterestId id);
}
