package com.example.fauna.partner.service.contract;

import com.example.fauna.partner.model.dto.CreatePartnerRequestDTO;
import com.example.fauna.partner.model.dto.PartnerCandidateDTO;
import com.example.fauna.partner.model.dto.PartnerProfileDTO;
import com.example.fauna.partner.model.dto.PartnerRequestDTO;
import com.example.fauna.partner.model.dto.PetMatchDTO;
import com.example.fauna.partner.model.dto.UpsertPartnerProfileDTO;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.UUID;

public interface IMatchmakingService {

    PartnerProfileDTO upsertProfile(UUID userId, UpsertPartnerProfileDTO dto);

    void deactivateProfile(UUID userId, UUID petId);

    Page<PartnerCandidateDTO> getFeed(UUID userId, UUID petId, int page, int size, boolean refresh);

    PartnerRequestDTO createRequest(UUID userId, CreatePartnerRequestDTO dto);

    PartnerRequestDTO acceptRequest(UUID userId, UUID requestId);

    PartnerRequestDTO rejectRequest(UUID userId, UUID requestId);

    void cancelRequest(UUID userId, UUID requestId);

    List<PartnerRequestDTO> getIncomingRequests(UUID userId);

    List<PartnerRequestDTO> getOutgoingRequests(UUID userId);

    List<PetMatchDTO> getMatches(UUID userId, UUID petId);

    PetMatchDTO endMatch(UUID userId, UUID matchId);
}
