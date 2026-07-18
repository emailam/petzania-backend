package com.example.fauna.partner.service.impl;

import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna.chat.model.dto.ChatDTO;
import com.example.fauna.chat.service.contract.IChatService;
import com.example.fauna.notification.service.impl.NotificationPublisher;
import com.example.fauna.partner.model.dto.PartnerCandidateDTO;
import com.example.fauna.partner.model.dto.PartnerProfileDTO;
import com.example.fauna.partner.model.dto.PetMatchDTO;
import com.example.fauna.partner.model.dto.SwipeRequestDTO;
import com.example.fauna.partner.model.dto.SwipeResultDTO;
import com.example.fauna.partner.model.dto.UpsertPartnerProfileDTO;
import com.example.fauna.partner.model.entity.PetMatch;
import com.example.fauna.partner.model.entity.PetPartnerProfile;
import com.example.fauna.partner.model.entity.PetSwipe;
import com.example.fauna.partner.model.exception.PartnerProfileNotFound;
import com.example.fauna.partner.model.exception.SwipeNotAllowed;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.partner.repository.PetPartnerProfileRepository;
import com.example.fauna.partner.repository.PetSwipeRepository;
import com.example.fauna.partner.service.contract.IMatchmakingConversionService;
import com.example.fauna.partner.service.contract.IMatchmakingService;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.exception.PetNotFound;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.social.model.exception.SocialBlockingExist;
import com.example.fauna.social.repository.BlockRepository;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.user.repository.UserRepository;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@AllArgsConstructor
@Transactional
public class MatchmakingService implements IMatchmakingService {

    private final PetRepository petRepository;
    private final UserRepository userRepository;
    private final PetPartnerProfileRepository partnerProfileRepository;
    private final PetSwipeRepository swipeRepository;
    private final PetMatchRepository matchRepository;
    private final BlockRepository blockRepository;
    private final IChatService chatService;
    private final NotificationPublisher notificationPublisher;
    private final IMatchmakingConversionService conversionService;
    private final PartnerFeedCache feedCache;

    @Override
    public PartnerProfileDTO upsertProfile(UUID userId, UpsertPartnerProfileDTO dto) {
        Pet pet = requireOwnedPet(dto.getPetId(), userId);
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
        if (!partnerProfileRepository.existsByPetIdAndActiveTrue(petId)) {
            throw new PartnerProfileNotFound("Activate a partner profile for this pet before browsing.");
        }
        User viewer = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFound("User not found with ID: " + userId));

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
                ageInYears(viewerPet.getDateOfBirth()));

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

        List<PartnerCandidateDTO> content = pageIds.stream()
                .map(petsById::get)
                .filter(Objects::nonNull)
                .map(pet -> conversionService.mapToCandidateDTO(
                        pet, ownersById.get(pet.getUserId()), viewer.getLatitude(), viewer.getLongitude()))
                .toList();

        return new PageImpl<>(content, pageable, total);
    }

    @Override
    public SwipeResultDTO swipe(UUID userId, SwipeRequestDTO dto) {
        UUID fromPetId = dto.getFromPetId();
        UUID toPetId = dto.getToPetId();
        if (fromPetId.equals(toPetId)) {
            throw new SwipeNotAllowed("A pet cannot be matched with itself.");
        }

        Pet fromPet = requireOwnedPet(fromPetId, userId);
        Pet toPet = petRepository.findById(toPetId)
                .orElseThrow(() -> new PetNotFound("Pet not found with ID: " + toPetId));

        if (toPet.getUserId().equals(userId)) {
            throw new SwipeNotAllowed("You cannot swipe on your own pet.");
        }
        if (!partnerProfileRepository.existsByPetIdAndActiveTrue(toPetId)) {
            throw new SwipeNotAllowed("This pet is not available for matchmaking.");
        }
        if (fromPet.getSpecies() != toPet.getSpecies()) {
            throw new SwipeNotAllowed("Pets must be the same species.");
        }
        if (fromPet.getGender() == toPet.getGender()) {
            throw new SwipeNotAllowed("Pets must be of opposite gender.");
        }

        UUID toOwnerId = toPet.getUserId();
        if (blockRepository.existsByBlockerIdAndBlockedId(userId, toOwnerId)
                || blockRepository.existsByBlockerIdAndBlockedId(toOwnerId, userId)) {
            throw new SocialBlockingExist("Operation blocked due to existing block relationship");
        }

        PetSwipe swipe = swipeRepository.findByFromPetIdAndToPetId(fromPetId, toPetId)
                .orElseGet(() -> PetSwipe.builder().fromPetId(fromPetId).toPetId(toPetId).build());
        swipe.setLiked(dto.getLiked());
        swipeRepository.save(swipe);

        if (!dto.getLiked() || !swipeRepository.existsByFromPetIdAndToPetIdAndLikedTrue(toPetId, fromPetId)) {
            return SwipeResultDTO.builder().matched(false).build();
        }

        PetMatch match = createOrGetMatch(fromPetId, toPetId);
        ChatDTO chat = chatService.createChatIfNotExists(userId, toOwnerId);
        if (match.getChatId() == null) {
            match.setChatId(chat.getChatId());
            match = matchRepository.save(match);
        }

        notificationPublisher.sendPartnerMatchNotification(toOwnerId, userId, match.getId(), fromPet.getName());
        notificationPublisher.sendPartnerMatchNotification(userId, toOwnerId, match.getId(), toPet.getName());

        return SwipeResultDTO.builder()
                .matched(true)
                .match(conversionService.mapToMatchDTO(match, fromPetId, toPet))
                .build();
    }

    @Override
    public List<PetMatchDTO> getMatches(UUID userId, UUID petId) {
        requireOwnedPet(petId, userId);
        List<PetMatch> matches = matchRepository.findByPet(petId);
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

    private PetMatch createOrGetMatch(UUID petId1, UUID petId2) {
        UUID petAId = petId1.compareTo(petId2) <= 0 ? petId1 : petId2;
        UUID petBId = petId1.compareTo(petId2) <= 0 ? petId2 : petId1;
        return matchRepository.findByPetAIdAndPetBId(petAId, petBId)
                .orElseGet(() -> matchRepository.save(
                        PetMatch.builder().petAId(petAId).petBId(petBId).build()));
    }

    private Pet requireOwnedPet(UUID petId, UUID userId) {
        Pet pet = petRepository.findById(petId)
                .orElseThrow(() -> new PetNotFound("Pet not found with ID: " + petId));
        if (!pet.getUserId().equals(userId)) {
            throw new UserAccessDenied("You can only act on your own pets.");
        }
        return pet;
    }

    private static int ageInYears(LocalDate dateOfBirth) {
        return Period.between(dateOfBirth, LocalDate.now()).getYears();
    }
}
