package com.example.fauna.partner.service.contract;

import com.example.fauna.partner.model.dto.PartnerCandidateDTO;
import com.example.fauna.partner.model.dto.PartnerProfileDTO;
import com.example.fauna.partner.model.dto.PetMatchDTO;
import com.example.fauna.partner.model.dto.SwipeRequestDTO;
import com.example.fauna.partner.model.dto.SwipeResultDTO;
import com.example.fauna.partner.model.dto.UpsertPartnerProfileDTO;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.UUID;

public interface IMatchmakingService {

    PartnerProfileDTO upsertProfile(UUID userId, UpsertPartnerProfileDTO dto);

    void deactivateProfile(UUID userId, UUID petId);

    Page<PartnerCandidateDTO> getFeed(UUID userId, UUID petId, int page, int size, boolean refresh);

    SwipeResultDTO swipe(UUID userId, SwipeRequestDTO dto);

    List<PetMatchDTO> getMatches(UUID userId, UUID petId);
}
