package com.example.fauna.pet.service.impl;

import com.example.fauna.activity.repository.ActivityReactionRepository;
import com.example.fauna.activity.repository.ActivityRepository;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.cloud.service.impl.MediaService;
import com.example.fauna.notification.repository.NotificationRepository;
import com.example.fauna.partner.service.impl.PartnerFeedCache;
import com.example.fauna.pet.constant.PetConstants;
import com.example.fauna.pet.model.dto.PetDTO;
import com.example.fauna.pet.model.dto.UpdatePetDTO;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.model.exception.PetLimitExceeded;
import com.example.fauna.pet.model.exception.PetNotFound;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.pet.service.contract.IPetConversionService;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.partner.repository.PetPartnerRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PetServiceTest {
    @Mock private PetRepository petRepository;
    @Mock private IPetConversionService petConversionService;
    @Mock private MediaService mediaService;
    @Mock private PetMatchRepository petMatchRepository;
    @Mock private PetPartnerRequestRepository petPartnerRequestRepository;
    @Mock private ActivityRepository activityRepository;
    @Mock private ActivityReactionRepository activityReactionRepository;
    @Mock private NotificationRepository notificationRepository;
    @Mock private PartnerFeedCache partnerFeedCache;
    @InjectMocks private PetService petService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    @Test
    void savePet_success() {
        Pet pet = buildPet();
        when(petRepository.countByUserId(pet.getUserId())).thenReturn(0L);
        when(petRepository.save(pet)).thenReturn(pet);
        assertEquals(pet, petService.savePet(pet));
        verify(mediaService).assertMediaForPurpose(
                pet.getMyPicturesMediaIds(), MediaPurpose.PET_GALLERY, pet.getUserId());
        verify(mediaService).assertMediaForPurpose(
                pet.getMyVaccinesMediaIds(), MediaPurpose.VACCINE_RECORD, pet.getUserId());
    }

    @Test
    void savePet_doesNotValidateSpeciesBreedCombination() {
        Pet pet = buildPet();
        pet.setSpecies(PetSpecies.CAT);
        pet.setBreed("LABRADOR_RETRIEVER");
        when(petRepository.countByUserId(pet.getUserId())).thenReturn(0L);
        when(petRepository.save(pet)).thenReturn(pet);

        assertEquals(pet, petService.savePet(pet));
        verify(petRepository).save(pet);
    }

    @Test
    void savePet_whenAtLimit_throws() {
        Pet pet = buildPet();
        when(petRepository.countByUserId(pet.getUserId()))
                .thenReturn((long) PetConstants.MAX_PETS_PER_USER);
        assertThrows(PetLimitExceeded.class, () -> petService.savePet(pet));
        verify(petRepository, never()).save(any());
    }

    @Test
    void getPetById_found() {
        Pet pet = buildPet();
        UUID id = pet.getPetId();
        PetDTO dto = new PetDTO();
        when(petRepository.findById(id)).thenReturn(Optional.of(pet));
        when(petConversionService.mapToPetDTO(pet)).thenReturn(dto);
        assertEquals(dto, petService.getPetById(id));
    }

    @Test
    void getPetById_notFound() {
        UUID id = UUID.randomUUID();
        when(petRepository.findById(id)).thenReturn(Optional.empty());
        assertThrows(PetNotFound.class, () -> petService.getPetById(id));
    }

    @Test
    void getPetsByUserId_returnsList() {
        UUID userId = UUID.randomUUID();
        List<Pet> pets = List.of(buildPet());
        when(petRepository.findByUserId(userId)).thenReturn(pets);
        assertEquals(pets, petService.getPetsByUserId(userId));
    }

    @Test
    void partialUpdatePet_success() {
        Pet pet = buildPet();
        UUID id = pet.getPetId();
        UpdatePetDTO dto = new UpdatePetDTO();
        dto.setName("NewName");
        when(petRepository.findById(id)).thenReturn(Optional.of(pet));
        when(petRepository.save(any())).thenReturn(pet);
        Pet updated = petService.partialUpdatePet(id, dto);
        assertEquals("NewName", updated.getName());
        verify(partnerFeedCache).evictAll();
    }

    @Test
    void partialUpdatePet_acceptsBreedWithoutSpeciesValidation() {
        Pet pet = buildPet();
        UUID id = pet.getPetId();
        UpdatePetDTO dto = new UpdatePetDTO();
        dto.setBreed("PERSIAN");
        when(petRepository.findById(id)).thenReturn(Optional.of(pet));
        when(petRepository.save(pet)).thenReturn(pet);

        Pet updated = petService.partialUpdatePet(id, dto);

        assertEquals("PERSIAN", updated.getBreed());
    }

    @Test
    void partialUpdatePet_preservesBreedValue() {
        Pet pet = buildPet();
        UUID id = pet.getPetId();
        UpdatePetDTO dto = new UpdatePetDTO();
        dto.setBreed("golden retriever");
        when(petRepository.findById(id)).thenReturn(Optional.of(pet));
        when(petRepository.save(pet)).thenReturn(pet);

        Pet updated = petService.partialUpdatePet(id, dto);

        assertEquals("golden retriever", updated.getBreed());
    }

    @Test
    void partialUpdatePet_replacesPicturesAndCleansOnlyRemovedMedia() {
        Pet pet = buildPet();
        UUID id = pet.getPetId();
        UUID oldPicture = pet.getMyPicturesMediaIds().getFirst();
        UUID newPicture = UUID.randomUUID();
        List<UUID> replacement = List.of(newPicture);
        UpdatePetDTO dto = new UpdatePetDTO();
        dto.setMyPicturesMediaIds(replacement);
        when(petRepository.findById(id)).thenReturn(Optional.of(pet));
        when(petRepository.save(pet)).thenReturn(pet);

        Pet updated = petService.partialUpdatePet(id, dto);

        assertEquals(replacement, updated.getMyPicturesMediaIds());
        verify(mediaService).assertMediaForPurpose(
                replacement, MediaPurpose.PET_GALLERY, pet.getUserId());
        verify(mediaService).cleanupRemovedMedia(
                List.of(oldPicture), replacement, pet.getUserId());
        verify(mediaService, never()).cleanupRemovedMedia(
                eq(pet.getMyVaccinesMediaIds()), any(), any());
    }

    @Test
    void partialUpdatePet_notFound_throws() {
        UUID id = UUID.randomUUID();
        UpdatePetDTO dto = new UpdatePetDTO();
        when(petRepository.findById(id)).thenReturn(Optional.empty());
        assertThrows(PetNotFound.class, () -> petService.partialUpdatePet(id, dto));
    }

    @Test
    void deleteById_success() {
        UUID id = UUID.randomUUID();
        doNothing().when(petRepository).deleteById(id);
        assertDoesNotThrow(() -> petService.deleteById(id));
        verify(activityReactionRepository).softDeleteOnActivitiesReferencingPet(eq(id), any());
        verify(activityRepository).softDeleteByReferencedPet(eq(id), any());
        verify(notificationRepository).softDeleteByPetId(eq(id), any());
        verify(petMatchRepository).endActiveMatchesForPets(eq(List.of(id)), any());
        verify(petPartnerRequestRepository).cancelPendingForPets(List.of(id));
        verify(partnerFeedCache).evictAll();
        verify(petRepository).deleteById(id);
    }

    private Pet buildPet() {
        return Pet.builder()
                .petId(UUID.randomUUID())
                .name("Fluffy")
                .description("A cute pet")
                .gender(Gender.MALE)
                .dateOfBirth(LocalDate.of(2020, 1, 1))
                .breed("LABRADOR_RETRIEVER")
                .species(PetSpecies.DOG)
                .myVaccinesMediaIds(List.of(UUID.randomUUID()))
                .myPicturesMediaIds(List.of(UUID.randomUUID()))
                .userId(UUID.randomUUID())
                .build();
    }
}
