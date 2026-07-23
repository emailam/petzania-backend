package com.example.fauna.pet.controller;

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

import java.time.LocalDate;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class PetControllerIntegrationTests extends IntegrationTestBase {

    @Autowired private IUserService userService;
    @Autowired private IPetService petService;
    @Autowired private PetRepository petRepository;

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
    void createPet_breedInvalidForSpecies_returnsNotAcceptable() throws Exception {
        PetDTO dto = newPetDto("BadBreed");
        dto.setSpecies(PetSpecies.DOG);
        dto.setBreed("PERSIAN"); // a cat breed, invalid for a dog

        mockMvc.perform(post("/api/pet")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isNotAcceptable());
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
}
