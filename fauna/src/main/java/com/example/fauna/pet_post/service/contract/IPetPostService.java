package com.example.fauna.pet_post.service;

import com.example.fauna.pet_post.model.dto.CreatePetPostDTO;
import com.example.fauna.pet_post.model.dto.PetPostDTO;
import com.example.fauna.pet_post.model.dto.PetPostReactionUserDTO;
import com.example.fauna.pet_post.model.dto.UpdatePetPostDTO;
import org.springframework.data.domain.Page;

import java.util.UUID;

public interface IPetPostService {
    PetPostDTO createPetPost(CreatePetPostDTO createPetPostDTO, UUID ownerId);

    PetPostDTO getPetPostById(UUID petPostId, UUID viewerUserId);

    PetPostDTO updatePetPost(UUID petPostId, UpdatePetPostDTO updatePetPostDTO, UUID userId);

    void deletePetPostById(UUID petPostId, UUID userId);

    PetPostDTO toggleReact(UUID postId, UUID userId);

    Page<PetPostDTO> getAllPetPostsByUserId(UUID requesterUserId, UUID userId, int page, int size);

    Page<PetPostReactionUserDTO> getPostReactions(UUID postId, UUID viewerUserId, int page, int size);
}
