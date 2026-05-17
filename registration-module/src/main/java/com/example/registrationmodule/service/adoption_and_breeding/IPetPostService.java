package com.example.registrationmodule.service.adoption_and_breeding;

import com.example.registrationmodule.model.dto.petpost.CreatePetPostDTO;
import com.example.registrationmodule.model.dto.petpost.PetPostDTO;
import com.example.registrationmodule.model.dto.petpost.PetPostFilterDTO;
import com.example.registrationmodule.model.dto.petpost.UpdatePetPostDTO;
import com.example.registrationmodule.model.enumeration.InterestType;
import org.springframework.data.domain.Page;

import java.util.UUID;

public interface IPetPostService {

    PetPostDTO createPetPost(CreatePetPostDTO createPetPostDTO, UUID ownerId);

    PetPostDTO getPetPostById(UUID petPostId);

    PetPostDTO updatePetPost(UUID petPostId, UpdatePetPostDTO updatePetPostDTO, UUID userId);

    void deletePetPostById(UUID petPostId, UUID userId);

    PetPostDTO toggleReact(UUID postId, UUID userId);

    void markInterest(UUID postId, UUID userId, InterestType interestType);
    void removeInterest(UUID postId, UUID userId);

    Page<PetPostDTO> getFilteredPosts(UUID userId, PetPostFilterDTO filter, int page, int size);

    Page<PetPostDTO> getAllPetPostsByUserId(UUID requesterUserId, UUID userId, int page, int size);
}
