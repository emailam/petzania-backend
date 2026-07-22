package com.example.fauna.partner.service.impl;

import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna.notification.service.impl.NotificationPublisher;
import com.example.fauna.partner.model.dto.CreatePartnerRequestDTO;
import com.example.fauna.partner.model.dto.PartnerCandidateDTO;
import com.example.fauna.partner.model.dto.PartnerProfileDTO;
import com.example.fauna.partner.model.dto.PartnerRequestDTO;
import com.example.fauna.partner.model.dto.PetMatchDTO;
import com.example.fauna.partner.model.dto.UpsertPartnerProfileDTO;
import com.example.fauna.partner.model.entity.PetMatch;
import com.example.fauna.partner.model.entity.PetPartnerProfile;
import com.example.fauna.partner.model.entity.PetPartnerRequest;
import com.example.fauna.partner.model.enums.PartnerRequestStatus;
import com.example.fauna.partner.model.exception.LocationRequired;
import com.example.fauna.partner.model.exception.PartnerProfileNotFound;
import com.example.fauna.partner.model.exception.PartnerRequestNotAllowed;
import com.example.fauna.partner.model.exception.PartnerRequestNotFound;
import com.example.fauna.partner.model.exception.PetAlreadyMatched;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.partner.repository.PetPartnerProfileRepository;
import com.example.fauna.partner.repository.PetPartnerRequestRepository;
import com.example.fauna.partner.service.contract.IMatchmakingConversionService;
import com.example.fauna.partner.service.contract.IMatchmakingService;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.exception.PetNotFound;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.social.util.BlockGuard;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.user.repository.UserRepository;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.example.fauna._common.constant.CommonConstants.MAX_MATCH_DISTANCE_KM;

@Service
@AllArgsConstructor
@Transactional
public class MatchmakingService implements IMatchmakingService {

    private final PetRepository petRepository;
    private final UserRepository userRepository;
    private final PetPartnerProfileRepository partnerProfileRepository;
    private final PetPartnerRequestRepository requestRepository;
    private final PetMatchRepository matchRepository;
    private final BlockGuard blockGuard;
    private final NotificationPublisher notificationPublisher;
    private final IMatchmakingConversionService conversionService;
    private final PartnerFeedCache feedCache;

    @Override
    public PartnerProfileDTO upsertProfile(UUID userId, UpsertPartnerProfileDTO dto) {
        Pet pet = requireOwnedPet(dto.getPetId(), userId);
        if (Boolean.TRUE.equals(dto.getActive())) {
            requireLocation(userId);
        }
        PetPartnerProfile profile = partnerProfileRepository.findByPetId(pet.getPetId())
                .orElseGet(() -> PetPartnerProfile.builder().petId(pet.getPetId()).build());
        profile.setActive(dto.getActive());
        profile.setBio(dto.getBio());
        return conversionService.mapToPartnerProfileDTO(partnerProfileRepository.save(profile));
    }

    @Override
    public void deactivateProfile(UUID userId, UUID petId) {
        requireOwnedPet(petId, userId);
        PetPartnerProfile profile = partnerProfileRepository.findByPetId(petId)
                .orElseThrow(() -> new PartnerProfileNotFound("No partner profile for pet: " + petId));
        profile.setActive(false);
        partnerProfileRepository.save(profile);
    }

    @Override
    public Page<PartnerCandidateDTO> getFeed(UUID userId, UUID petId, int page, int size, boolean refresh) {
        Pet viewerPet = requireOwnedPet(petId, userId);
        PetPartnerProfile viewerProfile = partnerProfileRepository.findByPetId(petId)
                .filter(PetPartnerProfile::isActive)
                .orElseThrow(() -> new PartnerProfileNotFound(
                        "Activate a partner profile for this pet before browsing."));
        User viewer = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFound("User not found with ID: " + userId));
        requireLocation(viewer);

        if (refresh) {
            feedCache.evict(petId);
        }

        List<UUID> rankedIds = feedCache.rankedCandidateIds(
                petId,
                userId,
                viewerPet.getSpecies().name(),
                viewerPet.getGender().name(),
                viewerPet.getBreed(),
                viewer.getLatitude(),
                viewer.getLongitude(),
                ageInYears(viewerPet.getDateOfBirth()),
                MAX_MATCH_DISTANCE_KM,
                viewerProfile.getBio());

        PageRequest pageable = PageRequest.of(page, size);
        int total = rankedIds.size();
        int from = page * size;
        if (from >= total) {
            return new PageImpl<>(List.of(), pageable, total);
        }
        List<UUID> pageIds = rankedIds.subList(from, Math.min(from + size, total));

        Map<UUID, Pet> petsById = petRepository.findAllById(pageIds).stream()
                .collect(Collectors.toMap(Pet::getPetId, Function.identity()));
        List<UUID> ownerIds = pageIds.stream()
                .map(petsById::get)
                .filter(Objects::nonNull)
                .map(Pet::getUserId)
                .distinct()
                .toList();
        Map<UUID, User> ownersById = userRepository.findAllById(ownerIds).stream()
                .collect(Collectors.toMap(User::getUserId, Function.identity()));
        Map<UUID, PetPartnerProfile> profilesByPetId = partnerProfileRepository.findByPetIdIn(pageIds).stream()
                .collect(Collectors.toMap(PetPartnerProfile::getPetId, Function.identity()));

        List<PartnerCandidateDTO> content = pageIds.stream()
                .map(petsById::get)
                .filter(Objects::nonNull)
                .map(pet -> {
                    PetPartnerProfile profile = profilesByPetId.get(pet.getPetId());
                    return conversionService.mapToCandidateDTO(
                            pet, ownersById.get(pet.getUserId()), viewer.getLatitude(), viewer.getLongitude(),
                            profile == null ? null : profile.getBio());
                })
                .toList();

        return new PageImpl<>(content, pageable, total);
    }

    @Override
    public PartnerRequestDTO createRequest(UUID userId, CreatePartnerRequestDTO dto) {
        UUID fromPetId = dto.getFromPetId();
        UUID toPetId = dto.getToPetId();
        if (fromPetId.equals(toPetId)) {
            throw new PartnerRequestNotAllowed("A pet cannot request itself.");
        }

        Pet fromPet = requireOwnedPet(fromPetId, userId);
        Pet toPet = petRepository.findById(toPetId)
                .orElseThrow(() -> new PetNotFound("Pet not found with ID: " + toPetId));

        if (toPet.getUserId().equals(userId)) {
            throw new PartnerRequestNotAllowed("You cannot request your own pet.");
        }
        if (!partnerProfileRepository.existsByPetIdAndActiveTrue(fromPetId)
                || !partnerProfileRepository.existsByPetIdAndActiveTrue(toPetId)) {
            throw new PartnerRequestNotAllowed("Both pets need an active partner profile.");
        }
        if (fromPet.getSpecies() != toPet.getSpecies()) {
            throw new PartnerRequestNotAllowed("Pets must be the same species.");
        }
        if (fromPet.getGender() == toPet.getGender()) {
            throw new PartnerRequestNotAllowed("Pets must be of opposite gender.");
        }
        if (matchRepository.existsActiveByPet(fromPetId) || matchRepository.existsActiveByPet(toPetId)) {
            throw new PetAlreadyMatched("One of the pets already has an active partner.");
        }
        if (requestRepository.existsByFromPetIdAndToPetIdAndStatus(fromPetId, toPetId, PartnerRequestStatus.PENDING)
                || requestRepository.existsByFromPetIdAndToPetIdAndStatus(toPetId, fromPetId, PartnerRequestStatus.PENDING)) {
            throw new PartnerRequestNotAllowed("A pending request already exists for this pet pair.");
        }

        UUID toOwnerId = toPet.getUserId();
        blockGuard.assertNotBlocked(userId, toOwnerId);

        PetPartnerRequest request = requestRepository.save(PetPartnerRequest.builder()
                .fromPetId(fromPetId)
                .toPetId(toPetId)
                .fromOwnerId(userId)
                .toOwnerId(toOwnerId)
                .status(PartnerRequestStatus.PENDING)
                .build());

        feedCache.evict(fromPetId);
        feedCache.evict(toPetId);

        notificationPublisher.sendPartnerRequestNotification(toOwnerId, userId, fromPetId, fromPet.getName());

        return conversionService.mapToRequestDTO(request, fromPet, toPet);
    }

    @Override
    public PartnerRequestDTO acceptRequest(UUID userId, UUID requestId) {
        PetPartnerRequest request = requestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new PartnerRequestNotFound("Partner request not found: " + requestId));

        if (!request.getToOwnerId().equals(userId)) {
            throw new UserAccessDenied("Only the target owner can accept this request.");
        }
        if (request.getStatus() != PartnerRequestStatus.PENDING) {
            throw new PartnerRequestNotAllowed("Request is no longer pending.");
        }

        blockGuard.assertNotBlocked(request.getFromOwnerId(), request.getToOwnerId());

        if (matchRepository.existsActiveByPet(request.getFromPetId())
                || matchRepository.existsActiveByPet(request.getToPetId())) {
            throw new PetAlreadyMatched("One of the pets already has an active partner.");
        }

        Pet fromPet = petRepository.findById(request.getFromPetId())
                .orElseThrow(() -> new PetNotFound("Pet not found with ID: " + request.getFromPetId()));
        Pet toPet = petRepository.findById(request.getToPetId())
                .orElseThrow(() -> new PetNotFound("Pet not found with ID: " + request.getToPetId()));

        PetMatch match;
        try {
            match = createActiveMatch(request.getFromPetId(), request.getToPetId());
        } catch (DataIntegrityViolationException ex) {
            throw new PetAlreadyMatched("One of the pets already has an active partner.");
        }

        request.setStatus(PartnerRequestStatus.ACCEPTED);
        requestRepository.save(request);
        requestRepository.cancelOtherPendingForPets(
                request.getId(),
                Set.of(request.getFromPetId(), request.getToPetId()));

        // Bulk UPDATE can leave managed pets stale; reload before DTO mapping.
        fromPet = petRepository.findById(request.getFromPetId())
                .orElseThrow(() -> new PetNotFound("Pet not found with ID: " + request.getFromPetId()));
        toPet = petRepository.findById(request.getToPetId())
                .orElseThrow(() -> new PetNotFound("Pet not found with ID: " + request.getToPetId()));

        feedCache.evict(request.getFromPetId());
        feedCache.evict(request.getToPetId());

        notificationPublisher.sendPartnerMatchNotification(
                request.getFromOwnerId(), userId, toPet.getPetId(), toPet.getName());
        notificationPublisher.sendPartnerMatchNotification(
                userId, request.getFromOwnerId(), fromPet.getPetId(), fromPet.getName());

        return conversionService.mapToRequestDTO(request, fromPet, toPet);
    }

    @Override
    public PartnerRequestDTO rejectRequest(UUID userId, UUID requestId) {
        PetPartnerRequest request = requestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new PartnerRequestNotFound("Partner request not found: " + requestId));
        if (!request.getToOwnerId().equals(userId)) {
            throw new UserAccessDenied("Only the target owner can reject this request.");
        }
        if (request.getStatus() != PartnerRequestStatus.PENDING) {
            throw new PartnerRequestNotAllowed("Request is no longer pending.");
        }
        request.setStatus(PartnerRequestStatus.REJECTED);
        requestRepository.save(request);
        feedCache.evict(request.getFromPetId());
        feedCache.evict(request.getToPetId());
        return toRequestDto(request);
    }

    @Override
    public void cancelRequest(UUID userId, UUID requestId) {
        PetPartnerRequest request = requestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new PartnerRequestNotFound("Partner request not found: " + requestId));
        if (!request.getFromOwnerId().equals(userId)) {
            throw new UserAccessDenied("Only the requester can cancel this request.");
        }
        if (request.getStatus() != PartnerRequestStatus.PENDING) {
            throw new PartnerRequestNotAllowed("Request is no longer pending.");
        }
        request.setStatus(PartnerRequestStatus.CANCELLED);
        requestRepository.save(request);
        feedCache.evict(request.getFromPetId());
        feedCache.evict(request.getToPetId());
    }

    @Override
    public List<PartnerRequestDTO> getIncomingRequests(UUID userId) {
        return requestRepository.findByToOwnerIdAndStatusOrderByCreatedAtDesc(userId, PartnerRequestStatus.PENDING)
                .stream()
                .map(this::toRequestDto)
                .toList();
    }

    @Override
    public List<PartnerRequestDTO> getOutgoingRequests(UUID userId) {
        return requestRepository.findByFromOwnerIdAndStatusOrderByCreatedAtDesc(userId, PartnerRequestStatus.PENDING)
                .stream()
                .map(this::toRequestDto)
                .toList();
    }

    @Override
    public List<PetMatchDTO> getMatches(UUID userId, UUID petId) {
        requireOwnedPet(petId, userId);
        List<PetMatch> matches = matchRepository.findActiveByPet(petId);
        List<UUID> partnerPetIds = matches.stream()
                .map(m -> m.getPetAId().equals(petId) ? m.getPetBId() : m.getPetAId())
                .toList();
        Map<UUID, Pet> partnersById = petRepository.findAllById(partnerPetIds).stream()
                .collect(Collectors.toMap(Pet::getPetId, Function.identity()));

        return matches.stream()
                .map(m -> {
                    UUID partnerPetId = m.getPetAId().equals(petId) ? m.getPetBId() : m.getPetAId();
                    return conversionService.mapToMatchDTO(m, petId, partnersById.get(partnerPetId));
                })
                .filter(dto -> dto.getPartnerPet() != null)
                .toList();
    }

    @Override
    public PetMatchDTO endMatch(UUID userId, UUID matchId) {
        PetMatch match = matchRepository.findById(matchId)
                .orElseThrow(() -> new PartnerRequestNotFound("Match not found: " + matchId));
        if (!match.isActive()) {
            throw new PartnerRequestNotAllowed("Relationship already ended.");
        }

        Pet petA = petRepository.findById(match.getPetAId())
                .orElseThrow(() -> new PetNotFound("Pet not found with ID: " + match.getPetAId()));
        Pet petB = petRepository.findById(match.getPetBId())
                .orElseThrow(() -> new PetNotFound("Pet not found with ID: " + match.getPetBId()));

        if (!petA.getUserId().equals(userId) && !petB.getUserId().equals(userId)) {
            throw new UserAccessDenied("Only a match owner can end the relationship.");
        }

        match.setEndedAt(Instant.now());
        matchRepository.save(match);
        feedCache.evict(match.getPetAId());
        feedCache.evict(match.getPetBId());

        UUID otherOwnerId = petA.getUserId().equals(userId) ? petB.getUserId() : petA.getUserId();
        Pet myPet = petA.getUserId().equals(userId) ? petA : petB;
        Pet partnerPet = petA.getUserId().equals(userId) ? petB : petA;
        notificationPublisher.sendPartnerEndedNotification(
                otherOwnerId, userId, myPet.getPetId(), myPet.getName());

        return conversionService.mapToMatchDTO(match, myPet.getPetId(), partnerPet);
    }

    private PartnerRequestDTO toRequestDto(PetPartnerRequest request) {
        Map<UUID, Pet> pets = petRepository.findAllById(
                        Stream.of(request.getFromPetId(), request.getToPetId()).toList())
                .stream()
                .collect(Collectors.toMap(Pet::getPetId, Function.identity()));
        return conversionService.mapToRequestDTO(
                request, pets.get(request.getFromPetId()), pets.get(request.getToPetId()));
    }

    private PetMatch createActiveMatch(UUID petId1, UUID petId2) {
        UUID petAId = petId1.compareTo(petId2) <= 0 ? petId1 : petId2;
        UUID petBId = petId1.compareTo(petId2) <= 0 ? petId2 : petId1;
        return matchRepository.save(PetMatch.builder().petAId(petAId).petBId(petBId).build());
    }

    private Pet requireOwnedPet(UUID petId, UUID userId) {
        Pet pet = petRepository.findById(petId)
                .orElseThrow(() -> new PetNotFound("Pet not found with ID: " + petId));
        if (!pet.getUserId().equals(userId)) {
            throw new UserAccessDenied("You can only act on your own pets.");
        }
        return pet;
    }

    private void requireLocation(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFound("User not found with ID: " + userId));
        requireLocation(user);
    }

    private void requireLocation(User user) {
        Double lat = user.getLatitude();
        Double lng = user.getLongitude();
        if (lat == null || lng == null || (lat == 0.0 && lng == 0.0)) {
            throw new LocationRequired("Add your location before using partner matching.");
        }
    }

    private static int ageInYears(LocalDate dateOfBirth) {
        return Period.between(dateOfBirth, LocalDate.now()).getYears();
    }
}
