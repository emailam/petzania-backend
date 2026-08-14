package com.example.fauna.pet.controller;

import com.example.fauna.cloud.model.entity.Media;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.cloud.repository.MediaRepository;
import com.example.fauna.pet.constant.PetConstants;
import com.example.fauna.pet.model.dto.PetDTO;
import com.example.fauna.pet.model.dto.UpdatePetDTO;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.pet.service.contract.IPetService;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.service.contract.IUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class PetControllerIntegrationTests extends IntegrationTestBase {

    @Autowired private IUserService userService;
    @Autowired private IPetService petService;
    @Autowired private PetRepository petRepository;
    @Autowired private MediaRepository mediaRepository;

    private User userA;
    private String token;

    @BeforeEach
    void init() throws Exception {
        userA = userService.saveUser(TestDataUtil.createTestUser("userA"));
        token = obtainAccessToken(userA.getEmail(), DEFAULT_PASSWORD);
    }

    private PetDTO newPetDto(String name) {
        return PetDTO.builder()
                .name(name)
                .description("A friendly pet")
                .gender(Gender.MALE)
                .dateOfBirth(LocalDate.now().minusYears(2))
                .breed("LABRADOR_RETRIEVER")
                .species(PetSpecies.DOG)
                .build();
    }

    @Test
    void createPet_addsToCurrentUser() throws Exception {
        mockMvc.perform(post("/api/pet")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(newPetDto("Buddy"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Buddy"))
                .andExpect(jsonPath("$.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.age").exists());
    }

    @Test
    void createPet_ignoresClientUserId_usesAuthenticatedUser() throws Exception {
        PetDTO dto = newPetDto("Buddy");
        dto.setUserId(UUID.randomUUID());

        mockMvc.perform(post("/api/pet")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(userA.getUserId().toString()));
    }

    @Test
    void createPet_whenAtLimit_returnsConflict() throws Exception {
        for (int i = 0; i < PetConstants.MAX_PETS_PER_USER; i++) {
            petService.savePet(TestDataUtil.createTestPet(
                    userA.getUserId(), "Pet" + i, PetSpecies.DOG, Gender.MALE, 12));
        }

        mockMvc.perform(post("/api/pet")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(newPetDto("Overflow"))))
                .andExpect(status().isConflict());
    }

    @Test
    void createPet_doesNotEnforceSpeciesBreedCombination() throws Exception {
        PetDTO dto = newPetDto("FreeTextBreed");
        dto.setSpecies(PetSpecies.DOG);
        dto.setBreed("PERSIAN");

        mockMvc.perform(post("/api/pet")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.species").value("DOG"))
                .andExpect(jsonPath("$.breed").value("PERSIAN"));
    }

    @Test
    void createPet_validCatBreed_succeeds() throws Exception {
        PetDTO dto = newPetDto("Whiskers");
        dto.setSpecies(PetSpecies.CAT);
        dto.setBreed("PERSIAN");

        mockMvc.perform(post("/api/pet")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.species").value("CAT"));
    }

    @Test
    void createPet_genderAll_returnsBadRequestBeforeDatabase() throws Exception {
        Map<String, Object> request = Map.of(
                "name", "Buddy",
                "gender", "ALL",
                "dateOfBirth", LocalDate.now().minusDays(1).toString(),
                "breed", "LABRADOR_RETRIEVER",
                "species", "DOG");

        mockMvc.perform(post("/api/pet")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createPet_bornToday_succeeds() throws Exception {
        PetDTO dto = newPetDto("Newborn");
        dto.setDateOfBirth(LocalDate.now());

        mockMvc.perform(post("/api/pet")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dateOfBirth").value(LocalDate.now().toString()));
    }

    @Test
    void getBreeds_returnsAllBreedsGroupedBySpecies() throws Exception {
        mockMvc.perform(get("/api/pet/breeds")
                        .header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cat", hasItem("PERSIAN")))
                .andExpect(jsonPath("$.cat", hasItem("OTHER")))
                .andExpect(jsonPath("$.cat", not(hasItem("LABRADOR_RETRIEVER"))))
                .andExpect(jsonPath("$.dog", hasItem("LABRADOR_RETRIEVER")))
                .andExpect(jsonPath("$.dog", hasItem("OTHER")))
                .andExpect(jsonPath("$.dog", not(hasItem("PERSIAN"))));
    }

    @Test
    void createAndUpdatePet_mediaIdsRoundTripInPictureOrder() throws Exception {
        UUID firstPictureId = saveMedia(MediaPurpose.PET_GALLERY).getMediaId();
        UUID secondPictureId = saveMedia(MediaPurpose.PET_GALLERY).getMediaId();
        UUID vaccineId = saveMedia(MediaPurpose.VACCINE_RECORD).getMediaId();
        PetDTO dto = newPetDto("Buddy");
        dto.setMyPicturesMediaIds(List.of(firstPictureId, secondPictureId));
        dto.setMyVaccinesMediaIds(List.of(vaccineId));

        String response = mockMvc.perform(post("/api/pet")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.myPicturesMediaIds[0]").value(firstPictureId.toString()))
                .andExpect(jsonPath("$.myPicturesMediaIds[1]").value(secondPictureId.toString()))
                .andExpect(jsonPath("$.myVaccinesMediaIds[0]").value(vaccineId.toString()))
                .andExpect(jsonPath("$.myPicturesURLs", hasSize(2)))
                .andExpect(jsonPath("$.myVaccinesURLs", hasSize(1)))
                .andReturn()
                .getResponse()
                .getContentAsString();

        UUID petId = UUID.fromString(objectMapper.readTree(response).get("petId").asText());
        UpdatePetDTO update = new UpdatePetDTO();
        update.setMyPicturesMediaIds(List.of(secondPictureId, firstPictureId));

        mockMvc.perform(patch("/api/pet/{petId}", petId)
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myPicturesMediaIds[0]").value(secondPictureId.toString()))
                .andExpect(jsonPath("$.myPicturesMediaIds[1]").value(firstPictureId.toString()));
    }

    @Test
    void updatePet_omittedMediaListsKeepExistingMedia() throws Exception {
        UUID pictureId = saveMedia(MediaPurpose.PET_GALLERY).getMediaId();
        UUID vaccineId = saveMedia(MediaPurpose.VACCINE_RECORD).getMediaId();
        Pet pet = TestDataUtil.createTestPet(
                userA.getUserId(), "Buddy", PetSpecies.DOG, Gender.MALE, 24);
        pet.setMyPicturesMediaIds(List.of(pictureId));
        pet.setMyVaccinesMediaIds(List.of(vaccineId));
        pet = petService.savePet(pet);

        UpdatePetDTO update = new UpdatePetDTO();
        update.setName("Koky");

        mockMvc.perform(patch("/api/pet/{petId}", pet.getPetId())
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Koky"))
                .andExpect(jsonPath("$.myPicturesMediaIds[0]").value(pictureId.toString()))
                .andExpect(jsonPath("$.myVaccinesMediaIds[0]").value(vaccineId.toString()));

        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pets_pictures_media_ids WHERE pet_id = ? AND picture_media_id = ?",
                Long.class,
                pet.getPetId(),
                pictureId));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pets_vaccines_media_ids WHERE pet_id = ? AND vaccine_media_id = ?",
                Long.class,
                pet.getPetId(),
                vaccineId));
    }

    @Test
    void updatePet_emptyMediaListsClearExistingMediaAndDeleteOrphans() throws Exception {
        UUID pictureId = saveMedia(MediaPurpose.PET_GALLERY).getMediaId();
        UUID vaccineId = saveMedia(MediaPurpose.VACCINE_RECORD).getMediaId();
        Pet pet = TestDataUtil.createTestPet(
                userA.getUserId(), "Buddy", PetSpecies.DOG, Gender.MALE, 24);
        pet.setMyPicturesMediaIds(List.of(pictureId));
        pet.setMyVaccinesMediaIds(List.of(vaccineId));
        pet = petService.savePet(pet);

        UpdatePetDTO update = new UpdatePetDTO();
        update.setMyPicturesMediaIds(List.of());
        update.setMyVaccinesMediaIds(List.of());

        mockMvc.perform(patch("/api/pet/{petId}", pet.getPetId())
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myPicturesMediaIds", hasSize(0)))
                .andExpect(jsonPath("$.myVaccinesMediaIds", hasSize(0)))
                .andExpect(jsonPath("$.myPicturesURLs", hasSize(0)))
                .andExpect(jsonPath("$.myVaccinesURLs", hasSize(0)));

        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pets_pictures_media_ids WHERE pet_id = ?",
                Long.class,
                pet.getPetId()));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pets_vaccines_media_ids WHERE pet_id = ?",
                Long.class,
                pet.getPetId()));
        assertFalse(mediaRepository.existsById(pictureId));
        assertFalse(mediaRepository.existsById(vaccineId));
    }

    @Test
    void getPetById_found() throws Exception {
        Pet pet = petService.savePet(TestDataUtil.createTestPet(
                userA.getUserId(), "Buddy", PetSpecies.DOG, Gender.MALE, 24));

        mockMvc.perform(get("/api/pet/{petId}", pet.getPetId())
                        .header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.petId").value(pet.getPetId().toString()))
                .andExpect(jsonPath("$.name").value("Buddy"));
    }

    @Test
    void getPetById_notFound() throws Exception {
        mockMvc.perform(get("/api/pet/{petId}", UUID.randomUUID())
                        .header("Authorization", token))
                .andExpect(status().isNotFound());
    }

    @Test
    void getPetsByUserId_returnsList() throws Exception {
        petService.savePet(TestDataUtil.createTestPet(userA.getUserId(), "A", PetSpecies.DOG, Gender.MALE, 12));
        petService.savePet(TestDataUtil.createTestPet(userA.getUserId(), "B", PetSpecies.CAT, Gender.FEMALE, 18));

        mockMvc.perform(get("/api/user/{userId}/pets", userA.getUserId())
                        .header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void getPetsByUserId_ordersByCreationTimeThenId() throws Exception {
        Pet later = petService.savePet(TestDataUtil.createTestPet(
                userA.getUserId(), "Later", PetSpecies.DOG, Gender.MALE, 12));
        Pet earlier = petService.savePet(TestDataUtil.createTestPet(
                userA.getUserId(), "Earlier", PetSpecies.DOG, Gender.FEMALE, 18));

        Instant base = Instant.parse("2025-01-01T00:00:00Z");
        jdbcTemplate.update("UPDATE pets SET created_at = ? WHERE pet_id = ?",
                Timestamp.from(base.plusSeconds(1)), later.getPetId());
        jdbcTemplate.update("UPDATE pets SET created_at = ? WHERE pet_id = ?",
                Timestamp.from(base), earlier.getPetId());

        mockMvc.perform(get("/api/user/{userId}/pets", userA.getUserId())
                        .header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].petId").value(earlier.getPetId().toString()))
                .andExpect(jsonPath("$[1].petId").value(later.getPetId().toString()));
    }

    @Test
    void getPetsByUserId_empty() throws Exception {
        mockMvc.perform(get("/api/user/{userId}/pets", userA.getUserId())
                        .header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void getPetsByUserId_userNotFound() throws Exception {
        mockMvc.perform(get("/api/user/{userId}/pets", UUID.randomUUID())
                        .header("Authorization", token))
                .andExpect(status().isNotFound());
    }

    @Test
    void updatePet_ownerSucceeds() throws Exception {
        Pet pet = petService.savePet(TestDataUtil.createTestPet(
                userA.getUserId(), "Buddy", PetSpecies.DOG, Gender.MALE, 24));
        UpdatePetDTO update = new UpdatePetDTO();
        update.setName("Koky");
        update.setDescription("Updated");

        mockMvc.perform(patch("/api/pet/{petId}", pet.getPetId())
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Koky"))
                .andExpect(jsonPath("$.description").value("Updated"));
    }

    @Test
    void updatePet_blankName_returnsValidationError() throws Exception {
        Pet pet = petService.savePet(TestDataUtil.createTestPet(
                userA.getUserId(), "Buddy", PetSpecies.DOG, Gender.MALE, 24));

        mockMvc.perform(patch("/api/pet/{petId}", pet.getPetId())
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"   \"}"))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.message[0].field").value("name"))
                .andExpect(jsonPath("$.message[0].message").value("Name must not be blank."));
    }

    @Test
    void updatePet_blankBreed_returnsValidationError() throws Exception {
        Pet pet = petService.savePet(TestDataUtil.createTestPet(
                userA.getUserId(), "Buddy", PetSpecies.DOG, Gender.MALE, 24));

        mockMvc.perform(patch("/api/pet/{petId}", pet.getPetId())
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"breed\":\"   \"}"))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.message[0].field").value("breed"))
                .andExpect(jsonPath("$.message[0].message").value("Breed must not be blank."));
    }

    @Test
    void updatePet_genderAll_returnsBadRequestBeforeDatabase() throws Exception {
        Pet pet = petService.savePet(TestDataUtil.createTestPet(
                userA.getUserId(), "Buddy", PetSpecies.DOG, Gender.MALE, 24));

        mockMvc.perform(patch("/api/pet/{petId}", pet.getPetId())
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"gender\":\"ALL\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void updatePet_preservesFreeTextBreed() throws Exception {
        Pet pet = petService.savePet(TestDataUtil.createTestPet(
                userA.getUserId(), "Buddy", PetSpecies.DOG, Gender.MALE, 24));

        mockMvc.perform(patch("/api/pet/{petId}", pet.getPetId())
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"breed\":\"golden retriever\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.breed").value("golden retriever"));
    }

    @Test
    void updatePet_notFound() throws Exception {
        mockMvc.perform(patch("/api/pet/{petId}", UUID.randomUUID())
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdatePetDTO())))
                .andExpect(status().isNotFound());
    }

    @Test
    void updatePet_otherUserForbidden() throws Exception {
        User userB = userService.saveUser(TestDataUtil.createTestUser("userB"));
        Pet petB = petService.savePet(TestDataUtil.createTestPet(
                userB.getUserId(), "Other", PetSpecies.DOG, Gender.FEMALE, 12));
        UpdatePetDTO update = new UpdatePetDTO();
        update.setName("Hijack");

        mockMvc.perform(patch("/api/pet/{petId}", petB.getPetId())
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isForbidden());
    }

    @Test
    void deletePet_ownerSucceeds() throws Exception {
        Pet pet = petService.savePet(TestDataUtil.createTestPet(
                userA.getUserId(), "Buddy", PetSpecies.DOG, Gender.MALE, 24));

        mockMvc.perform(delete("/api/pet/{petId}", pet.getPetId())
                        .header("Authorization", token))
                .andExpect(status().isNoContent());

        assertFalse(petRepository.existsById(pet.getPetId()));
    }

    @Test
    void deletePet_notFound() throws Exception {
        mockMvc.perform(delete("/api/pet/{petId}", UUID.randomUUID())
                        .header("Authorization", token))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletePet_otherUserForbidden() throws Exception {
        User userB = userService.saveUser(TestDataUtil.createTestUser("userB"));
        Pet petB = petService.savePet(TestDataUtil.createTestPet(
                userB.getUserId(), "Other", PetSpecies.DOG, Gender.FEMALE, 12));

        mockMvc.perform(delete("/api/pet/{petId}", petB.getPetId())
                        .header("Authorization", token))
                .andExpect(status().isForbidden());

        assertTrue(petRepository.existsById(petB.getPetId()));
    }

    private Media saveMedia(MediaPurpose purpose) {
        return mediaRepository.save(Media.builder()
                .userId(userA.getUserId())
                .key(purpose.name().toLowerCase() + "/" + UUID.randomUUID() + ".jpg")
                .type("image/jpeg")
                .format("jpg")
                .purpose(purpose)
                .fileSizeBytes(1024)
                .uploadedAt(Instant.now())
                .build());
    }
}
