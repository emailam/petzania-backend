package com.example.fauna.pet_post.service;

import com.example.fauna.cloud.service.impl.MediaService;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.exception.PetNotFound;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.pet.service.contract.IPetConversionService;
import com.example.fauna.pet_post.model.entity.PetPost;
import com.example.fauna.pet_post.model.dto.PetPostDTO;
import com.example.fauna.pet_post.model.dto.PetPostReactionUserDTO;
import com.example.fauna.pet_post.repository.PetPostRepository;
import com.example.fauna.user.User;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
@Transactional
public class PetPostConversionService implements IPetPostConversionService {
    private final PetRepository petRepository;
    private final IPetConversionService petConversionService;
    private final MediaService mediaService;

    @Override
    public PetPostDTO mapToPetPostDTO(PetPost post, boolean reactedByMe) {
        Pet pet = petRepository.findById(post.getPetId())
                .orElseThrow(() -> new PetNotFound("Pet not found with ID: " + post.getPetId()));
        return PetPostDTO.builder()
                .postId(post.getPostId())
                .ownerId(post.getOwnerId())
                .petDTO(petConversionService.mapToPetDTO(pet))
                .description(post.getDescription())
                .latitude(post.getLatitude())
                .longitude(post.getLongitude())
                .postStatus(post.getPostStatus())
                .reactedByMe(reactedByMe)
                .reacts(post.getReacts())
                .createdAt(post.getCreatedAt())
                .updatedAt(post.getUpdatedAt())
                .build();
    }

    @Override
    public PetPostReactionUserDTO mapToPetPostReactionUserDTO(User user, boolean isFollowing) {
        if (user == null) {
            return null;
        }
        return PetPostReactionUserDTO.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .profilePictureURL(mediaService.resolveUrl(user.getProfilePictureMediaId()))
                .isFollowing(isFollowing)
                .build();
    }
}
