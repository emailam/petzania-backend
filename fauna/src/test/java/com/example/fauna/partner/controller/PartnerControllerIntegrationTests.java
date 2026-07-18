package com.example.fauna.partner.controller;

import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.partner.model.dto.SwipeRequestDTO;
import com.example.fauna.partner.model.entity.PetPartnerProfile;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.partner.repository.PetPartnerProfileRepository;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc(addFilters = false)
public class PartnerControllerIntegrationTests extends IntegrationTestBase {

    @Autowired private UserRepository userRepository;
    @Autowired private PetRepository petRepository;
    @Autowired private PetPartnerProfileRepository partnerProfileRepository;
    @Autowired private PetMatchRepository petMatchRepository;
    @Autowired private ChatRepository chatRepository;

    private User createUser(String name, double lat, double lng) {
        return userRepository.save(User.builder()
                .username(name)
                .email(name + "@example.com")
                .password("Password123#")
                .name("Test " + name)
                .verified(true)
                .isBlocked(false)
                .latitude(lat)
                .longitude(lng)
                .build());
    }

    private Pet createPet(UUID ownerId, PetSpecies species, Gender gender, String breed) {
        return petRepository.save(Pet.builder()
                .name("pet-" + UUID.randomUUID())
                .gender(gender)
                .dateOfBirth(LocalDate.now().minusYears(2))
                .breed(breed)
                .species(species)
                .userId(ownerId)
                .build());
    }

    private void optIn(UUID petId) {
        partnerProfileRepository.save(PetPartnerProfile.builder().petId(petId).active(true).build());
    }

    private void authAs(User user) {
        UserPrincipal principal = new UserPrincipal(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @Test
    void feed_returnsOppositeGenderSameSpeciesActiveCandidates() throws Exception {
        User owner = createUser("owner", 30.0, 31.0);
        Pet myPet = createPet(owner.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        optIn(myPet.getPetId());

        User u2 = createUser("candidate", 30.1, 31.1);
        Pet femaleDog = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(femaleDog.getPetId());

        // Should NOT appear: same gender, wrong species, and not opted in.
        // Usernames must be 5–32 chars (DB check constraint).
        Pet maleDog = createPet(createUser("user3", 30.0, 31.0).getUserId(), PetSpecies.DOG, Gender.MALE, "Poodle");
        optIn(maleDog.getPetId());
        Pet femaleCat = createPet(createUser("user4", 30.0, 31.0).getUserId(), PetSpecies.CAT, Gender.FEMALE, "Persian");
        optIn(femaleCat.getPetId());
        createPet(createUser("user5", 30.0, 31.0).getUserId(), PetSpecies.DOG, Gender.FEMALE, "Beagle"); // no profile

        authAs(owner);
        mockMvc.perform(get("/api/partner/feed").param("petId", myPet.getPetId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].pet.petId").value(femaleDog.getPetId().toString()));
    }

    @Test
    void feed_requiresActiveProfileForViewerPet() throws Exception {
        User owner = createUser("owner", 30.0, 31.0);
        Pet myPet = createPet(owner.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");

        authAs(owner);
        mockMvc.perform(get("/api/partner/feed").param("petId", myPet.getPetId().toString()))
                .andExpect(status().isNotFound());
    }

    @Test
    void swipe_likeWithoutReciprocal_noMatch() throws Exception {
        User owner = createUser("owner", 30.0, 31.0);
        Pet myPet = createPet(owner.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        optIn(myPet.getPetId());
        User u2 = createUser("candidate", 30.1, 31.1);
        Pet target = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(target.getPetId());

        authAs(owner);
        SwipeRequestDTO req = new SwipeRequestDTO(myPet.getPetId(), target.getPetId(), true);
        mockMvc.perform(post("/api/partner/swipe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matched").value(false));

        assertEquals(0, petMatchRepository.count());
    }

    @Test
    void swipe_mutualLike_createsMatchAndChat() throws Exception {
        User u1 = createUser("owner1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        optIn(p1.getPetId());
        User u2 = createUser("owner2", 30.1, 31.1);
        Pet p2 = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(p2.getPetId());

        // u2's pet likes u1's pet first.
        authAs(u2);
        mockMvc.perform(post("/api/partner/swipe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SwipeRequestDTO(p2.getPetId(), p1.getPetId(), true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matched").value(false));

        // u1's pet likes back -> match.
        authAs(u1);
        mockMvc.perform(post("/api/partner/swipe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SwipeRequestDTO(p1.getPetId(), p2.getPetId(), true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matched").value(true))
                .andExpect(jsonPath("$.match.chatId").exists());

        assertEquals(1, petMatchRepository.count());
        assertTrue(chatRepository.findByUsers(u1.getUserId(), u2.getUserId()).isPresent());
    }

    @Test
    void swipe_ownPet_rejected() throws Exception {
        User owner = createUser("owner", 30.0, 31.0);
        Pet p1 = createPet(owner.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        Pet p2 = createPet(owner.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(p2.getPetId());

        authAs(owner);
        mockMvc.perform(post("/api/partner/swipe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SwipeRequestDTO(p1.getPetId(), p2.getPetId(), true))))
                .andExpect(status().isBadRequest());
    }
}
