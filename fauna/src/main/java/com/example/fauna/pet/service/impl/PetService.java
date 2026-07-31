package com.example.fauna.pet.service.impl;

import com.example.fauna.activity.repository.ActivityReactionRepository;
import com.example.fauna.activity.repository.ActivityRepository;
import com.example.fauna.cloud.service.impl.MediaService;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.notification.repository.NotificationRepository;
import com.example.fauna.partner.service.impl.PartnerFeedCache;
import com.example.fauna.pet.constant.PetConstants;
import com.example.fauna.pet.model.dto.PetDTO;
import com.example.fauna.pet.model.dto.UpdatePetDTO;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.exception.InvalidPetBreed;
import com.example.fauna.pet.model.exception.PetLimitExceeded;
import com.example.fauna.pet.model.exception.PetNotFound;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.pet.validation.BreedForSpeciesValidator;
import com.example.fauna.pet.service.contract.IPetConversionService;
import com.example.fauna.pet.service.contract.IPetService;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.partner.repository.PetPartnerRequestRepository;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.example.fauna._common.constant.CommonConstants.PETS_CACHE_NAME;

@Service
@AllArgsConstructor
@Transactional
public class PetService implements IPetService {

    private final PetRepository petRepository;
    private final IPetConversionService petConversionService;
    private final MediaService mediaService;
    private final PetMatchRepository petMatchRepository;
    private final PetPartnerRequestRepository petPartnerRequestRepository;
    private final ActivityRepository activityRepository;
    private final ActivityReactionRepository activityReactionRepository;
    private final NotificationRepository notificationRepository;
    private final PartnerFeedCache partnerFeedCache;

    @Override
    public Pet savePet(Pet pet) {
        UUID userId = pet.getUserId();
        if (petRepository.countByUserId(userId) >= PetConstants.MAX_PETS_PER_USER) {
            throw new PetLimitExceeded(
                    "A user can have at most " + PetConstants.MAX_PETS_PER_USER + " pets.");
        }
        mediaService.assertMediaForPurpose(
                pet.getMyPicturesMediaIds(), MediaPurpose.PET_GALLERY, userId);
        mediaService.assertMediaForPurpose(
                pet.getMyVaccinesMediaIds(), MediaPurpose.VACCINE_RECORD, userId);
        return petRepository.save(pet);
    }

    @Override
    @Cacheable(value = PETS_CACHE_NAME, key = "#petId")
    public PetDTO getPetById(UUID petId) {
        Pet pet = petRepository.findById(petId)
                .orElseThrow(() -> new PetNotFound("Pet not found with ID: " + petId));
        return petConversionService.mapToPetDTO(pet);
    }

    @Override
    public List<Pet> getPetsByUserId(UUID userId) {
        return petRepository.findByUserId(userId);
    }

    @Override
    @CacheEvict(value = PETS_CACHE_NAME, key = "#petId")
    public Pet partialUpdatePet(UUID petId, UpdatePetDTO petDTO) {

        return petRepository.findById(petId).map(existingPet -> {
            UUID userId = existingPet.getUserId();
            List<UUID> oldPictures = existingPet.getMyPicturesMediaIds();
            List<UUID> oldVaccines = existingPet.getMyVaccinesMediaIds();

            Optional.ofNullable(petDTO.getName()).ifPresent(existingPet::setName);
            Optional.ofNullable(petDTO.getDescription()).ifPresent(existingPet::setDescription);
            Optional.ofNullable(petDTO.getGender()).ifPresent(existingPet::setGender);
            Optional.ofNullable(petDTO.getDateOfBirth()).ifPresent(existingPet::setDateOfBirth);
            Optional.ofNullable(petDTO.getBreed()).ifPresent(existingPet::setBreed);
            Optional.ofNullable(petDTO.getSpecies()).ifPresent(existingPet::setSpecies);

            if (!BreedForSpeciesValidator.isValidBreed(existingPet.getSpecies(), existingPet.getBreed())) {
                throw new InvalidPetBreed(
                        "Breed '" + existingPet.getBreed() + "' is not valid for species " + existingPet.getSpecies() + ".");
            }

            if (petDTO.getMyPicturesMediaIds() != null) {
                mediaService.assertMediaForPurpose(
                        petDTO.getMyPicturesMediaIds(), MediaPurpose.PET_GALLERY, userId);
                existingPet.setMyPicturesMediaIds(petDTO.getMyPicturesMediaIds());
            }
            if (petDTO.getMyVaccinesMediaIds() != null) {
                mediaService.assertMediaForPurpose(
                        petDTO.getMyVaccinesMediaIds(), MediaPurpose.VACCINE_RECORD, userId);
                existingPet.setMyVaccinesMediaIds(petDTO.getMyVaccinesMediaIds());
            }

            Pet saved = petRepository.save(existingPet);

            partnerFeedCache.evict(petId);

            if (petDTO.getMyPicturesMediaIds() != null) {
                mediaService.cleanupRemovedMedia(oldPictures, saved.getMyPicturesMediaIds(), userId);
            }
            if (petDTO.getMyVaccinesMediaIds() != null) {
                mediaService.cleanupRemovedMedia(oldVaccines, saved.getMyVaccinesMediaIds(), userId);
            }

            return saved;
        }).orElseThrow(() -> new PetNotFound("Pet does not exist"));
    }


    @Override
    @CacheEvict(value = PETS_CACHE_NAME, key = "#petId")
    public void deleteById(UUID petId) {
        List<UUID> petIds = List.of(petId);
        Instant now = Instant.now();
        petMatchRepository.endActiveMatchesForPets(petIds, now);
        petPartnerRequestRepository.cancelPendingForPets(petIds);
        activityReactionRepository.softDeleteOnActivitiesReferencingPet(petId, now);
        activityRepository.softDeleteByReferencedPet(petId, now);
        notificationRepository.softDeleteByPetId(petId, now);
        partnerFeedCache.evict(petId);
        petRepository.deleteById(petId);
    }

}