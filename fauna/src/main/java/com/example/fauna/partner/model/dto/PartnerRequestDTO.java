package com.example.fauna.partner.model.dto;

import com.example.fauna.partner.model.enums.PartnerRequestStatus;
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
public class PartnerRequestDTO {
    private UUID requestId;
    private PetDTO fromPet;
    private PetDTO toPet;
    private UUID fromOwnerId;
    private UUID toOwnerId;
    private PartnerRequestStatus status;
    private Instant createdAt;
}
