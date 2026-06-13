package com.example.fauna.repository.adoption_and_breeding;

import com.example.fauna.model.entity.adoption_and_breeding.PetPost;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

public interface PetPostRepository extends JpaRepository<PetPost, UUID>, JpaSpecificationExecutor<PetPost> {
}
