package com.example.fauna.partner.model.dto;

import com.example.fauna.pet.model.dto.PetDTO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class PartnerCandidateDTO {
    private PetDTO pet;
    private UUID ownerId;
    private String ownerUsername;
    private String ownerProfilePictureURL;
    private Double distanceKm;
    private String bio;
}
