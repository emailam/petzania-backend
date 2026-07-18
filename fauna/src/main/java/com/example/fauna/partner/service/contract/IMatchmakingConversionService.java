package com.example.fauna.partner.service.contract;

import com.example.fauna.partner.model.dto.PartnerCandidateDTO;
import com.example.fauna.partner.model.dto.PartnerProfileDTO;
import com.example.fauna.partner.model.dto.PetMatchDTO;
import com.example.fauna.partner.model.entity.PetMatch;
import com.example.fauna.partner.model.entity.PetPartnerProfile;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.user.model.entity.User;

public interface IMatchmakingConversionService {

    PartnerProfileDTO mapToPartnerProfileDTO(PetPartnerProfile profile);

    PartnerCandidateDTO mapToCandidateDTO(Pet candidatePet, User owner, double viewerLat, double viewerLng);

    PetMatchDTO mapToMatchDTO(PetMatch match, java.util.UUID viewerPetId, Pet partnerPet);
}
