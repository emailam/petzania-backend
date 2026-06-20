package com.example.fauna.service._impl.user_management;

import com.example.fauna.exception.pet.PetNotFound;
import com.example.fauna.model.dto.pet.PetDTO;
import com.example.fauna.model.dto.pet.UpdatePetDTO;
import com.example.fauna.model.entity.user_management.Pet;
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

    @Override
    public Pet savePet(Pet pet) {
        return petRepository.save(pet);
    }

    @Override
    @Cacheable(value = PETS_CACHE_NAME, key = "#petId")
    public PetDTO getPetDtoById(UUID petId) {
        Pet pet = petRepository.findById(petId)
                .orElseThrow(() -> new PetNotFound("Pet not found with ID: " + petId));
        return dtoConversionService.mapToPetDto(pet);
    }

    @Override
    public Optional<Pet> getPetById(UUID petId) {
        return petRepository.findById(petId);
    }

    @Override
    public List<Pet> getPetsByUserId(UUID userId) {
        return petRepository.findByUser_UserId(userId);
    }

    @Override
    public boolean existsById(UUID petId) {
        return petRepository.existsById(petId);
    }

    @Override
    @CacheEvict(value = PETS_CACHE_NAME, key = "#petId")
    public Pet partialUpdatePet(UUID petId, UpdatePetDTO petDto) {

        return petRepository.findById(petId).map(existingPet -> {
            Optional.ofNullable(petDto.getName()).ifPresent(existingPet::setName);
            Optional.ofNullable(petDto.getDescription()).ifPresent(existingPet::setDescription);
            Optional.ofNullable(petDto.getGender()).ifPresent(existingPet::setGender);
            Optional.ofNullable(petDto.getDateOfBirth()).ifPresent(existingPet::setDateOfBirth);
            Optional.ofNullable(petDto.getBreed()).ifPresent(existingPet::setBreed);
            Optional.ofNullable(petDto.getSpecies()).ifPresent(existingPet::setSpecies);
            Optional.ofNullable(petDto.getMyVaccinesURLs()).ifPresent(existingPet::setMyVaccinesURLs);
            Optional.ofNullable(petDto.getMyPicturesURLs()).ifPresent(existingPet::setMyPicturesURLs);

            return petRepository.save(existingPet);
        }).orElseThrow(() -> new PetNotFound("Pet does not exist"));
    }


    @Override
    @CacheEvict(value = PETS_CACHE_NAME, key = "#petId")
    public void deleteById(UUID petId) {
        petRepository.deleteById(petId);
    }

}