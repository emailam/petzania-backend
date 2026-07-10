package com.example.fauna.service._impl.user_management;

import com.example.fauna.exception.pet.PetNotFound;
import com.example.fauna.model.dto.pet.PetDTO;
import com.example.fauna.model.dto.pet.UpdatePetDTO;
import com.example.fauna.model.entity.user_management.Pet;
import com.example.fauna.model.enumeration.MediaPurpose;
import com.example.fauna.repository.user_management.PetRepository;
import com.example.fauna.service.IDTOConversionService;
import com.example.fauna.service.user_management.IPetService;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.example.fauna.constant.Constants.PETS_CACHE_NAME;

@Service
@AllArgsConstructor
@Transactional
public class PetService implements IPetService {

    private final PetRepository petRepository;
    private final IDTOConversionService dtoConversionService;
    private final MediaService mediaService;

    @Override
    public Pet savePet(Pet pet) {
        UUID userId = pet.getUserId();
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
        return dtoConversionService.mapToPetDto(pet);
    }

    @Override
    public List<Pet> getPetsByUserId(UUID userId) {
        return petRepository.findByUserId(userId);
    }

    @Override
    @CacheEvict(value = PETS_CACHE_NAME, key = "#petId")
    public Pet partialUpdatePet(UUID petId, UpdatePetDTO petDto) {

        return petRepository.findById(petId).map(existingPet -> {
            UUID userId = existingPet.getUserId();
            List<UUID> oldPictures = existingPet.getMyPicturesMediaIds();
            List<UUID> oldVaccines = existingPet.getMyVaccinesMediaIds();

            Optional.ofNullable(petDto.getName()).ifPresent(existingPet::setName);
            Optional.ofNullable(petDto.getDescription()).ifPresent(existingPet::setDescription);
            Optional.ofNullable(petDto.getGender()).ifPresent(existingPet::setGender);
            Optional.ofNullable(petDto.getDateOfBirth()).ifPresent(existingPet::setDateOfBirth);
            Optional.ofNullable(petDto.getBreed()).ifPresent(existingPet::setBreed);
            Optional.ofNullable(petDto.getSpecies()).ifPresent(existingPet::setSpecies);

            if (petDto.getMyPicturesMediaIds() != null) {
                mediaService.assertMediaForPurpose(
                        petDto.getMyPicturesMediaIds(), MediaPurpose.PET_GALLERY, userId);
                existingPet.setMyPicturesMediaIds(petDto.getMyPicturesMediaIds());
            }
            if (petDto.getMyVaccinesMediaIds() != null) {
                mediaService.assertMediaForPurpose(
                        petDto.getMyVaccinesMediaIds(), MediaPurpose.VACCINE_RECORD, userId);
                existingPet.setMyVaccinesMediaIds(petDto.getMyVaccinesMediaIds());
            }

            Pet saved = petRepository.save(existingPet);

            if (petDto.getMyPicturesMediaIds() != null) {
                mediaService.cleanupRemovedMedia(oldPictures, saved.getMyPicturesMediaIds(), userId);
            }
            if (petDto.getMyVaccinesMediaIds() != null) {
                mediaService.cleanupRemovedMedia(oldVaccines, saved.getMyVaccinesMediaIds(), userId);
            }

            return saved;
        }).orElseThrow(() -> new PetNotFound("Pet does not exist"));
    }


    @Override
    @CacheEvict(value = PETS_CACHE_NAME, key = "#petId")
    public void deleteById(UUID petId) {
        petRepository.deleteById(petId);
    }

}