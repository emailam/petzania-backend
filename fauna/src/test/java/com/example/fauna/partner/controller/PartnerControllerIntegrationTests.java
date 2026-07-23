package com.example.fauna.partner.controller;

import com.example.fauna.partner.model.dto.CreatePartnerRequestDTO;
import com.example.fauna.partner.model.entity.PetPartnerProfile;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.partner.repository.PetPartnerProfileRepository;
import com.example.fauna.partner.repository.PetPartnerRequestRepository;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc(addFilters = false)
public class PartnerControllerIntegrationTests extends IntegrationTestBase {

    @Autowired private UserRepository userRepository;
    @Autowired private PetRepository petRepository;
    @Autowired private PetPartnerProfileRepository partnerProfileRepository;
    @Autowired private PetMatchRepository petMatchRepository;
    @Autowired private PetPartnerRequestRepository requestRepository;
    @Autowired private com.example.fauna.pet.service.contract.IPetService petService;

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
    void feed_returnsOppositeGenderSameSpeciesCandidates() throws Exception {
        User owner = createUser("owner", 30.0, 31.0);
        Pet myPet = createPet(owner.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");

        User u2 = createUser("candidate", 30.1, 31.1);
        Pet femaleDog = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(femaleDog.getPetId());

        Pet maleDog = createPet(createUser("user3", 30.0, 31.0).getUserId(), PetSpecies.DOG, Gender.MALE, "Poodle");
        optIn(maleDog.getPetId());
        Pet femaleCat = createPet(createUser("user4", 30.0, 31.0).getUserId(), PetSpecies.CAT, Gender.FEMALE, "Persian");
        optIn(femaleCat.getPetId());
        Pet beagleNoProfile = createPet(createUser("user5", 30.0, 31.0).getUserId(), PetSpecies.DOG, Gender.FEMALE, "Beagle");

        authAs(owner);
        mockMvc.perform(get("/api/partner/feed").param("petId", myPet.getPetId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].pet.petId").value(org.hamcrest.Matchers.containsInAnyOrder(
                        femaleDog.getPetId().toString(), beagleNoProfile.getPetId().toString())));
    }

    @Test
    void feed_worksWithoutActivatingProfile() throws Exception {
        User owner = createUser("owner", 30.0, 31.0);
        Pet myPet = createPet(owner.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");

        User u2 = createUser("candidate", 30.1, 31.1);
        Pet femaleDog = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");

        authAs(owner);
        mockMvc.perform(get("/api/partner/feed").param("petId", myPet.getPetId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].pet.petId").value(femaleDog.getPetId().toString()));
    }

    @Test
    void request_accept_createsMatch_andCancelsOtherPending() throws Exception {
        User u1 = createUser("owner1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        optIn(p1.getPetId());

        User u2 = createUser("owner2", 30.1, 31.1);
        Pet p2 = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(p2.getPetId());

        User u3 = createUser("owner3", 30.2, 31.2);
        Pet p3 = createPet(u3.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Beagle");
        optIn(p3.getPetId());

        authAs(u1);
        String reqB = mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(p1.getPetId(), p2.getPetId()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.toOwnerId").value(u2.getUserId().toString()))
                .andReturn().getResponse().getContentAsString();
        UUID requestBId = UUID.fromString(objectMapper.readTree(reqB).get("requestId").asText());

        mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(p1.getPetId(), p3.getPetId()))))
                .andExpect(status().isCreated());

        authAs(u2);
        mockMvc.perform(post("/api/partner/requests/" + requestBId + "/accept"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        assertEquals(1, petMatchRepository.count());
        assertEquals(0, requestRepository.findByFromOwnerIdAndStatusOrderByCreatedAtDesc(
                u1.getUserId(), com.example.fauna.partner.model.enums.PartnerRequestStatus.PENDING).size());

        authAs(u1);
        mockMvc.perform(get("/api/partner/matches").param("petId", p1.getPetId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].partnerOwnerId").value(u2.getUserId().toString()));

        authAs(u1);
        mockMvc.perform(get("/api/partner/feed").param("petId", p1.getPetId().toString()).param("refresh", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void accept_whenAlreadyMatched_returnsConflict() throws Exception {
        User u1 = createUser("owner1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        optIn(p1.getPetId());
        User u2 = createUser("owner2", 30.1, 31.1);
        Pet p2 = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(p2.getPetId());
        User u3 = createUser("owner3", 30.2, 31.2);
        Pet p3 = createPet(u3.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Beagle");
        optIn(p3.getPetId());

        authAs(u1);
        String req2 = mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(p1.getPetId(), p2.getPetId()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID request2Id = UUID.fromString(objectMapper.readTree(req2).get("requestId").asText());

        // Directly create an active match for p1 with p3 to simulate race/prior match.
        UUID a = p1.getPetId().compareTo(p3.getPetId()) <= 0 ? p1.getPetId() : p3.getPetId();
        UUID b = p1.getPetId().compareTo(p3.getPetId()) <= 0 ? p3.getPetId() : p1.getPetId();
        petMatchRepository.save(com.example.fauna.partner.model.entity.PetMatch.builder()
                .petAId(a).petBId(b).build());

        authAs(u2);
        mockMvc.perform(post("/api/partner/requests/" + request2Id + "/accept"))
                .andExpect(status().isConflict());
    }

    @Test
    void deletingMatchedPet_endsMatch_freesPartner() {
        User u1 = createUser("delowner1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        optIn(p1.getPetId());
        User u2 = createUser("delowner2", 30.1, 31.1);
        Pet p2 = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(p2.getPetId());

        UUID a = p1.getPetId().compareTo(p2.getPetId()) <= 0 ? p1.getPetId() : p2.getPetId();
        UUID b = p1.getPetId().compareTo(p2.getPetId()) <= 0 ? p2.getPetId() : p1.getPetId();
        petMatchRepository.save(com.example.fauna.partner.model.entity.PetMatch.builder()
                .petAId(a).petBId(b).build());
        assertTrue(petMatchRepository.existsActiveByPet(p2.getPetId()));

        petService.deleteById(p1.getPetId());

        assertFalse(petMatchRepository.existsActiveByPet(p2.getPetId()));
    }

    @Test
    void request_ownPet_rejected() throws Exception {
        User owner = createUser("owner", 30.0, 31.0);
        Pet p1 = createPet(owner.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        Pet p2 = createPet(owner.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(p1.getPetId());
        optIn(p2.getPetId());

        authAs(owner);
        mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(p1.getPetId(), p2.getPetId()))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void endMatch_byEitherOwner() throws Exception {
        User u1 = createUser("owner1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        optIn(p1.getPetId());
        User u2 = createUser("owner2", 30.1, 31.1);
        Pet p2 = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(p2.getPetId());

        authAs(u1);
        String req = mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(p1.getPetId(), p2.getPetId()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID requestId = UUID.fromString(objectMapper.readTree(req).get("requestId").asText());

        authAs(u2);
        mockMvc.perform(post("/api/partner/requests/" + requestId + "/accept"))
                .andExpect(status().isOk());

        String matches = mockMvc.perform(get("/api/partner/matches").param("petId", p2.getPetId().toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        UUID matchId = UUID.fromString(objectMapper.readTree(matches).get(0).get("matchId").asText());

        mockMvc.perform(post("/api/partner/matches/" + matchId + "/end"))
                .andExpect(status().isOk());

        authAs(u1);
        mockMvc.perform(get("/api/partner/matches").param("petId", p1.getPetId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    // ---------- feed ranking / location ----------

    @Test
    void feed_excludesCandidatesBeyondMaxDistance() throws Exception {
        User owner = createUser("nearowner", 30.0, 31.0);
        Pet myPet = createPet(owner.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        optIn(myPet.getPetId());

        // ~11 km away -> included.
        Pet near = createPet(createUser("nearpet", 30.1, 31.0).getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(near.getPetId());
        // ~222 km away (2 deg latitude) -> beyond MAX_MATCH_DISTANCE_KM (100), excluded.
        Pet far = createPet(createUser("farpet", 32.0, 31.0).getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(far.getPetId());

        authAs(owner);
        mockMvc.perform(get("/api/partner/feed").param("petId", myPet.getPetId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].pet.petId").value(near.getPetId().toString()));
    }

    @Test
    void feed_ranksNearerCandidateFirst() throws Exception {
        User owner = createUser("rankowner", 30.0, 31.0);
        Pet myPet = createPet(owner.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        optIn(myPet.getPetId());

        Pet nearer = createPet(createUser("nearer", 30.1, 31.0).getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(nearer.getPetId());
        Pet farther = createPet(createUser("farther", 30.7, 31.0).getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(farther.getPetId());

        authAs(owner);
        mockMvc.perform(get("/api/partner/feed").param("petId", myPet.getPetId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].pet.petId").value(nearer.getPetId().toString()))
                .andExpect(jsonPath("$.content[1].pet.petId").value(farther.getPetId().toString()));
    }

    @Test
    void feed_excludesCandidateWithZeroLocation() throws Exception {
        User owner = createUser("zowner", 30.0, 31.0);
        Pet myPet = createPet(owner.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        optIn(myPet.getPetId());

        Pet noLoc = createPet(createUser("noloc", 0.0, 0.0).getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(noLoc.getPetId());

        authAs(owner);
        mockMvc.perform(get("/api/partner/feed").param("petId", myPet.getPetId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void feed_viewerWithoutLocation_returnsBadRequest() throws Exception {
        User owner = createUser("nolocviewer", 0.0, 0.0);
        Pet myPet = createPet(owner.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        optIn(myPet.getPetId());

        authAs(owner);
        mockMvc.perform(get("/api/partner/feed").param("petId", myPet.getPetId().toString()))
                .andExpect(status().isBadRequest());
    }

    // ---------- request lifecycle ----------

    @Test
    void rejectRequest_byTarget_setsRejected() throws Exception {
        User u1 = createUser("rejowner1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        optIn(p1.getPetId());
        User u2 = createUser("rejowner2", 30.1, 31.1);
        Pet p2 = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(p2.getPetId());

        authAs(u1);
        String req = mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(p1.getPetId(), p2.getPetId()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID requestId = UUID.fromString(objectMapper.readTree(req).get("requestId").asText());

        authAs(u2);
        mockMvc.perform(post("/api/partner/requests/" + requestId + "/reject"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        assertEquals(0, requestRepository.findByFromOwnerIdAndStatusOrderByCreatedAtDesc(
                u1.getUserId(), com.example.fauna.partner.model.enums.PartnerRequestStatus.PENDING).size());
        assertEquals(0, petMatchRepository.count());
    }

    @Test
    void rejectRequest_byNonTarget_forbidden() throws Exception {
        User u1 = createUser("rej2owner1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        optIn(p1.getPetId());
        User u2 = createUser("rej2owner2", 30.1, 31.1);
        Pet p2 = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(p2.getPetId());
        User u3 = createUser("rej2owner3", 30.2, 31.2);

        authAs(u1);
        String req = mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(p1.getPetId(), p2.getPetId()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID requestId = UUID.fromString(objectMapper.readTree(req).get("requestId").asText());

        authAs(u3);
        mockMvc.perform(post("/api/partner/requests/" + requestId + "/reject"))
                .andExpect(status().isForbidden());
    }

    @Test
    void cancelRequest_byRequester_removesPending() throws Exception {
        User u1 = createUser("canowner1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        optIn(p1.getPetId());
        User u2 = createUser("canowner2", 30.1, 31.1);
        Pet p2 = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(p2.getPetId());

        authAs(u1);
        String req = mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(p1.getPetId(), p2.getPetId()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID requestId = UUID.fromString(objectMapper.readTree(req).get("requestId").asText());

        mockMvc.perform(delete("/api/partner/requests/" + requestId))
                .andExpect(status().isNoContent());

        assertEquals(0, requestRepository.findByFromOwnerIdAndStatusOrderByCreatedAtDesc(
                u1.getUserId(), com.example.fauna.partner.model.enums.PartnerRequestStatus.PENDING).size());
    }

    @Test
    void createRequest_whenFromPetAlreadyMatched_returnsConflict() throws Exception {
        User u1 = createUser("matowner1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        optIn(p1.getPetId());
        User u2 = createUser("matowner2", 30.1, 31.1);
        Pet p2 = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(p2.getPetId());
        User u3 = createUser("matowner3", 30.2, 31.2);
        Pet p3 = createPet(u3.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Beagle");
        optIn(p3.getPetId());

        // p1 is already actively matched with p3.
        UUID a = p1.getPetId().compareTo(p3.getPetId()) <= 0 ? p1.getPetId() : p3.getPetId();
        UUID b = p1.getPetId().compareTo(p3.getPetId()) <= 0 ? p3.getPetId() : p1.getPetId();
        petMatchRepository.save(com.example.fauna.partner.model.entity.PetMatch.builder()
                .petAId(a).petBId(b).build());

        authAs(u1);
        mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(p1.getPetId(), p2.getPetId()))))
                .andExpect(status().isConflict());
    }

    @Test
    void deletingPet_cancelsItsPendingRequests() throws Exception {
        User u1 = createUser("delreqowner1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        optIn(p1.getPetId());
        User u2 = createUser("delreqowner2", 30.1, 31.1);
        Pet p2 = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        optIn(p2.getPetId());

        authAs(u1);
        mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(p1.getPetId(), p2.getPetId()))))
                .andExpect(status().isCreated());
        assertEquals(1, requestRepository.findByFromOwnerIdAndStatusOrderByCreatedAtDesc(
                u1.getUserId(), com.example.fauna.partner.model.enums.PartnerRequestStatus.PENDING).size());

        petService.deleteById(p1.getPetId());

        assertEquals(0, requestRepository.findByFromOwnerIdAndStatusOrderByCreatedAtDesc(
                u1.getUserId(), com.example.fauna.partner.model.enums.PartnerRequestStatus.PENDING).size());
    }

    @Test
    void block_cancelsPendingPartnerRequest() throws Exception {
        User u1 = createUser("blockowner1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        User u2 = createUser("blockowner2", 30.1, 31.1);
        Pet p2 = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");

        authAs(u1);
        mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(p1.getPetId(), p2.getPetId()))))
                .andExpect(status().isCreated());
        assertEquals(1, requestRepository.findByFromOwnerIdAndStatusOrderByCreatedAtDesc(
                u1.getUserId(), com.example.fauna.partner.model.enums.PartnerRequestStatus.PENDING).size());

        mockMvc.perform(post("/api/friends/block/{userId}", u2.getUserId()))
                .andExpect(status().isCreated());

        assertEquals(0, requestRepository.findByFromOwnerIdAndStatusOrderByCreatedAtDesc(
                u1.getUserId(), com.example.fauna.partner.model.enums.PartnerRequestStatus.PENDING).size());
        assertEquals(1, requestRepository.findByFromOwnerIdAndStatusOrderByCreatedAtDesc(
                u1.getUserId(), com.example.fauna.partner.model.enums.PartnerRequestStatus.CANCELLED).size());
    }
}
