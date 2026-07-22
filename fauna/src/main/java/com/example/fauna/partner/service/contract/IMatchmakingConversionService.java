package com.example.fauna.partner.service.contract;

import com.example.fauna.partner.model.dto.PartnerCandidateDTO;
import com.example.fauna.partner.model.dto.PartnerProfileDTO;
import com.example.fauna.partner.model.dto.PartnerRequestDTO;
import com.example.fauna.partner.model.dto.PetMatchDTO;
import com.example.fauna.partner.model.entity.PetMatch;
import com.example.fauna.partner.model.entity.PetPartnerProfile;
import com.example.fauna.partner.model.entity.PetPartnerRequest;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.user.model.entity.User;

import java.util.UUID;

public interface IMatchmakingConversionService {

    PartnerProfileDTO mapToPartnerProfileDTO(PetPartnerProfile profile);

    PartnerCandidateDTO mapToCandidateDTO(Pet candidatePet, User owner, double viewerLat, double viewerLng, String bio);

    PetMatchDTO mapToMatchDTO(PetMatch match, UUID viewerPetId, Pet partnerPet);

    PartnerRequestDTO mapToRequestDTO(PetPartnerRequest request, Pet fromPet, Pet toPet);
}
