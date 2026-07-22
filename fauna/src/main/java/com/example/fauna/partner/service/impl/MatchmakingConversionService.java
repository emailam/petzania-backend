package com.example.fauna.partner.service.impl;

import com.example.fauna.cloud.service.impl.MediaService;
import com.example.fauna.partner.model.dto.PartnerCandidateDTO;
import com.example.fauna.partner.model.dto.PartnerProfileDTO;
import com.example.fauna.partner.model.dto.PartnerRequestDTO;
import com.example.fauna.partner.model.dto.PetMatchDTO;
import com.example.fauna.partner.model.entity.PetMatch;
import com.example.fauna.partner.model.entity.PetPartnerProfile;
import com.example.fauna.partner.model.entity.PetPartnerRequest;
import com.example.fauna.partner.service.contract.IMatchmakingConversionService;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.service.contract.IPetConversionService;
import com.example.fauna.user.model.entity.User;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@AllArgsConstructor
public class MatchmakingConversionService implements IMatchmakingConversionService {

    private final IPetConversionService petConversionService;
    private final MediaService mediaService;

    @Override
    public PartnerProfileDTO mapToPartnerProfileDTO(PetPartnerProfile profile) {
        if (profile == null) {
            return null;
        }
        return PartnerProfileDTO.builder()
                .id(profile.getId())
                .petId(profile.getPetId())
                .active(profile.isActive())
                .bio(profile.getBio())
                .createdAt(profile.getCreatedAt())
                .updatedAt(profile.getUpdatedAt())
                .build();
    }

    @Override
    public PartnerCandidateDTO mapToCandidateDTO(Pet candidatePet, User owner, double viewerLat, double viewerLng, String bio) {
        Double distanceKm = null;
        if (hasLocation(viewerLat, viewerLng) && hasLocation(owner.getLatitude(), owner.getLongitude())) {
            distanceKm = haversineKm(viewerLat, viewerLng, owner.getLatitude(), owner.getLongitude());
        }
        return PartnerCandidateDTO.builder()
                .pet(petConversionService.mapToPetDTO(candidatePet))
                .ownerId(owner.getUserId())
                .ownerUsername(owner.getUsername())
                .ownerProfilePictureURL(mediaService.resolveUrl(owner.getProfilePictureMediaId()))
                .distanceKm(distanceKm)
                .bio(bio)
                .build();
    }

    @Override
    public PetMatchDTO mapToMatchDTO(PetMatch match, UUID viewerPetId, Pet partnerPet) {
        return PetMatchDTO.builder()
                .matchId(match.getId())
                .myPetId(viewerPetId)
                .partnerPet(petConversionService.mapToPetDTO(partnerPet))
                .partnerOwnerId(partnerPet != null ? partnerPet.getUserId() : null)
                .createdAt(match.getCreatedAt())
                .build();
    }

    @Override
    public PartnerRequestDTO mapToRequestDTO(PetPartnerRequest request, Pet fromPet, Pet toPet) {
        return PartnerRequestDTO.builder()
                .requestId(request.getId())
                .fromPet(petConversionService.mapToPetDTO(fromPet))
                .toPet(petConversionService.mapToPetDTO(toPet))
                .fromOwnerId(request.getFromOwnerId())
                .toOwnerId(request.getToOwnerId())
                .status(request.getStatus())
                .createdAt(request.getCreatedAt())
                .build();
    }

    private static boolean hasLocation(Double lat, Double lng) {
        return lat != null && lng != null && (lat != 0.0 || lng != 0.0);
    }

    private static double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double earthRadiusKm = 6371;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return earthRadiusKm * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
