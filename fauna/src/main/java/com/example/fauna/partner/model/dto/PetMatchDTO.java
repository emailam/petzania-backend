package com.example.fauna.partner.model.dto;

import com.example.fauna.pet.model.dto.PetDTO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class PetMatchDTO {
    private UUID matchId;
    private UUID myPetId;
    private PetDTO partnerPet;
    private UUID partnerOwnerId;
    private Instant createdAt;
}
