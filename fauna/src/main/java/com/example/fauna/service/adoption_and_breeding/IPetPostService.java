package com.example.fauna.service.adoption_and_breeding;

import com.example.fauna.model.dto.petpost.CreatePetPostDTO;
import com.example.fauna.model.dto.petpost.PetPostDTO;
import com.example.fauna.model.dto.petpost.PetPostReactionUserDTO;
import com.example.fauna.model.dto.petpost.UpdatePetPostDTO;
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
