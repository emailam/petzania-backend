package com.example.fauna.model.dto.petpost;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PetPostReactionUserDTO {
    private UUID userId;
    private String username;
    private String profilePictureURL;
    private boolean isFollowing;
}
