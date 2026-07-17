package com.example.fauna.pet_post.service;

import com.example.fauna.pet_post.model.entity.PetPost;
import com.example.fauna.pet_post.model.dto.PetPostDTO;
import com.example.fauna.pet_post.model.dto.PetPostReactionUserDTO;
import com.example.fauna.user.User;

public interface IPetPostConversionService {
    PetPostDTO mapToPetPostDTO(PetPost post, boolean reactedByMe);

    PetPostReactionUserDTO mapToPetPostReactionUserDTO(User user, boolean isFollowing);
}
