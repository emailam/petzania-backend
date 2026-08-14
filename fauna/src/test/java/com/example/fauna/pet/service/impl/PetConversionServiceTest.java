package com.example.fauna.pet.service.impl;

import com.example.fauna.cloud.service.impl.MediaService;
import com.example.fauna.pet.model.dto.PetDTO;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PetConversionServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private MediaService mediaService;
    @InjectMocks private PetConversionService conversionService;

    @Test
    void mapToPetDTO_returnsMediaIdsAndUrlsInTheSameOrder() {
        UUID firstPicture = UUID.randomUUID();
        UUID secondPicture = UUID.randomUUID();
        UUID vaccine = UUID.randomUUID();
        List<UUID> pictureIds = new ArrayList<>(List.of(firstPicture, secondPicture));
        List<UUID> vaccineIds = new ArrayList<>(List.of(vaccine));
        when(mediaService.resolveUrlMap(pictureIds)).thenReturn(Map.of(
                firstPicture, "https://media/first.jpg",
                secondPicture, "https://media/second.jpg"));
        when(mediaService.resolveUrlMap(vaccineIds)).thenReturn(
                Map.of(vaccine, "https://media/vaccine.pdf"));

        Pet pet = Pet.builder()
                .petId(UUID.randomUUID())
                .name("Buddy")
                .gender(Gender.MALE)
                .dateOfBirth(LocalDate.now().minusYears(2))
                .breed("LABRADOR_RETRIEVER")
                .species(PetSpecies.DOG)
                .myPicturesMediaIds(pictureIds)
                .myVaccinesMediaIds(vaccineIds)
                .userId(UUID.randomUUID())
                .build();

        PetDTO dto = conversionService.mapToPetDTO(pet);

        assertEquals(List.of(firstPicture, secondPicture), dto.getMyPicturesMediaIds());
        assertEquals(List.of("https://media/first.jpg", "https://media/second.jpg"),
                dto.getMyPicturesURLs());
        assertEquals(List.of(vaccine), dto.getMyVaccinesMediaIds());
        assertEquals(List.of("https://media/vaccine.pdf"), dto.getMyVaccinesURLs());
    }

    @Test
    void getPetAge_usesCorrectSingularAndPluralWords() {
        LocalDate today = LocalDate.now();

        assertEquals("1 day", conversionService.getPetAge(today));
        assertEquals("1 day", conversionService.getPetAge(today.minusDays(1)));
        assertEquals("10 days", conversionService.getPetAge(today.minusDays(10)));
        assertEquals("1 month", conversionService.getPetAge(today.minusMonths(1)));
        assertEquals("1 year", conversionService.getPetAge(today.minusYears(1)));
        assertEquals("1 year 1 month",
                conversionService.getPetAge(today.minusYears(1).minusMonths(1)));
        assertEquals("2 years 2 months",
                conversionService.getPetAge(today.minusYears(2).minusMonths(2)));
    }
}
