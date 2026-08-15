package com.example.fauna.partner.controller;

import com.example.fauna.partner.model.dto.CreatePartnerRequestDTO;
import com.example.fauna.partner.model.entity.PetMatch;
import com.example.fauna.partner.model.enums.PartnerRequestStatus;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.partner.repository.PetPartnerRequestRepository;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.pet.service.contract.IPetService;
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

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc(addFilters = false)
public class PartnerControllerIntegrationTests extends IntegrationTestBase {

    @Autowired private UserRepository userRepository;
    @Autowired private PetRepository petRepository;
    @Autowired private PetMatchRepository petMatchRepository;
    @Autowired private PetPartnerRequestRepository requestRepository;
    @Autowired private IPetService petService;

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
        return createPet(ownerId, species, gender, breed, null);
    }

    private Pet createPet(UUID ownerId, PetSpecies species, Gender gender, String breed, String description) {
        return petRepository.save(Pet.builder()
                .name("pet-" + UUID.randomUUID())
                .description(description)
                .gender(gender)
                .dateOfBirth(LocalDate.now().minusYears(2))
                .breed(breed)
                .species(species)
                .userId(ownerId)
                .build());
    }

    private void authAs(User user) {
        UserPrincipal principal = new UserPrincipal(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private void saveActiveMatch(UUID petId1, UUID petId2) {
        UUID a = petId1.compareTo(petId2) <= 0 ? petId1 : petId2;
        UUID b = petId1.compareTo(petId2) <= 0 ? petId2 : petId1;
        petMatchRepository.save(PetMatch.builder().petAId(a).petBId(b).build());
    }

    private UUID createPartnerRequest(User sender, Pet fromPet, Pet toPet) throws Exception {
        authAs(sender);
        String response = mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(fromPet.getPetId(), toPet.getPetId()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("requestId").asText());
    }

    // ---------- single-pet gate (no partner profile) ----------

    @Test
    void feed_singlePet_browsesAndSeesOtherSinglesWithoutProfile() throws Exception {
        User owner = createUser("owner", 30.0, 31.0);
        Pet myPet = createPet(owner.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador", "friendly lab");

        Pet femaleDog = createPet(createUser("candidate", 30.1, 31.1).getUserId(),
                PetSpecies.DOG, Gender.FEMALE, "Labrador", "playful");
        createPet(createUser("user3", 30.0, 31.0).getUserId(), PetSpecies.DOG, Gender.MALE, "Poodle");
        createPet(createUser("user4", 30.0, 31.0).getUserId(), PetSpecies.CAT, Gender.FEMALE, "Persian");
        Pet beagle = createPet(createUser("user5", 30.0, 31.0).getUserId(),
                PetSpecies.DOG, Gender.FEMALE, "Beagle");

        authAs(owner);
        mockMvc.perform(get("/api/partner/feed").param("petId", myPet.getPetId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].pet.petId").value(containsInAnyOrder(
                        femaleDog.getPetId().toString(), beagle.getPetId().toString())))
                .andExpect(jsonPath("$.content[?(@.pet.petId=='" + femaleDog.getPetId() + "')].pet.description")
                        .value(org.hamcrest.Matchers.hasItem("playful")))
                .andExpect(jsonPath("$.content[*].bio").doesNotExist());
    }

    @Test
    void feed_matchedViewer_returnsConflict() throws Exception {
        User u1 = createUser("mview1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        Pet p2 = createPet(createUser("mview2", 30.1, 31.1).getUserId(),
                PetSpecies.DOG, Gender.FEMALE, "Labrador");
        saveActiveMatch(p1.getPetId(), p2.getPetId());

        authAs(u1);
        mockMvc.perform(get("/api/partner/feed").param("petId", p1.getPetId().toString()))
                .andExpect(status().isConflict());
    }

    @Test
    void feed_matchedCandidate_excludedFromOthersFeed() throws Exception {
        User viewerOwner = createUser("viewerowner", 30.0, 31.0);
        Pet viewer = createPet(viewerOwner.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");

        Pet matchedFemale = createPet(createUser("matchedfemale", 30.1, 31.1).getUserId(),
                PetSpecies.DOG, Gender.FEMALE, "Labrador");
        Pet herPartner = createPet(createUser("herpartner", 30.2, 31.2).getUserId(),
                PetSpecies.DOG, Gender.MALE, "Beagle");
        saveActiveMatch(matchedFemale.getPetId(), herPartner.getPetId());

        Pet singleFemale = createPet(createUser("singlefemale", 30.15, 31.15).getUserId(),
                PetSpecies.DOG, Gender.FEMALE, "Poodle");

        authAs(viewerOwner);
        mockMvc.perform(get("/api/partner/feed")
                        .param("petId", viewer.getPetId().toString())
                        .param("refresh", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].pet.petId").value(singleFemale.getPetId().toString()));
    }

    @Test
    void endMatch_returnsPetToFeed() throws Exception {
        User u1 = createUser("endf1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        User u2 = createUser("endf2", 30.1, 31.1);
        Pet p2 = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");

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

        authAs(u1);
        mockMvc.perform(get("/api/partner/feed").param("petId", p1.getPetId().toString()))
                .andExpect(status().isConflict());

        String matches = mockMvc.perform(get("/api/partner/matches").param("petId", p1.getPetId().toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        UUID matchId = UUID.fromString(objectMapper.readTree(matches).get(0).get("matchId").asText());

        mockMvc.perform(post("/api/partner/matches/" + matchId + "/end"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/partner/feed")
                        .param("petId", p1.getPetId().toString())
                        .param("refresh", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].pet.petId").value(p2.getPetId().toString()));
    }

    @Test
    void createRequest_whenFromPetAlreadyMatched_returnsConflict() throws Exception {
        User u1 = createUser("matowner1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        Pet p2 = createPet(createUser("matowner2", 30.1, 31.1).getUserId(),
                PetSpecies.DOG, Gender.FEMALE, "Labrador");
        Pet p3 = createPet(createUser("matowner3", 30.2, 31.2).getUserId(),
                PetSpecies.DOG, Gender.FEMALE, "Beagle");
        saveActiveMatch(p1.getPetId(), p3.getPetId());

        authAs(u1);
        mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(p1.getPetId(), p2.getPetId()))))
                .andExpect(status().isConflict());
    }

    @Test
    void profileEndpoints_removed() throws Exception {
        User owner = createUser("noprof", 30.0, 31.0);
        Pet pet = createPet(owner.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        authAs(owner);
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/partner/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"petId\":\"" + pet.getPetId() + "\",\"active\":true}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/partner/profile/" + pet.getPetId()))
                .andExpect(status().isNotFound());
    }

    // ---------- request / match lifecycle ----------

    @Test
    void request_accept_createsMatch_andCancelsOtherPending() throws Exception {
        User u1 = createUser("owner1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        User u2 = createUser("owner2", 30.1, 31.1);
        Pet p2 = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        User u3 = createUser("owner3", 30.2, 31.2);
        Pet p3 = createPet(u3.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Beagle");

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
                u1.getUserId(), PartnerRequestStatus.PENDING).size());

        authAs(u1);
        mockMvc.perform(get("/api/partner/matches").param("petId", p1.getPetId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].partnerOwnerId").value(u2.getUserId().toString()));

        mockMvc.perform(get("/api/partner/feed").param("petId", p1.getPetId().toString()).param("refresh", "true"))
                .andExpect(status().isConflict());
    }

    @Test
    void accept_whenAlreadyMatched_returnsConflict() throws Exception {
        User u1 = createUser("owner1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        User u2 = createUser("owner2", 30.1, 31.1);
        Pet p2 = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        Pet p3 = createPet(createUser("owner3", 30.2, 31.2).getUserId(),
                PetSpecies.DOG, Gender.FEMALE, "Beagle");

        authAs(u1);
        String req2 = mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(p1.getPetId(), p2.getPetId()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID request2Id = UUID.fromString(objectMapper.readTree(req2).get("requestId").asText());

        saveActiveMatch(p1.getPetId(), p3.getPetId());

        authAs(u2);
        mockMvc.perform(post("/api/partner/requests/" + request2Id + "/accept"))
                .andExpect(status().isConflict());
    }

    @Test
    void deletingMatchedPet_endsMatch_freesPartner() {
        User u1 = createUser("delowner1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        Pet p2 = createPet(createUser("delowner2", 30.1, 31.1).getUserId(),
                PetSpecies.DOG, Gender.FEMALE, "Labrador");
        saveActiveMatch(p1.getPetId(), p2.getPetId());
        assertTrue(petMatchRepository.existsActiveByPet(p2.getPetId()));

        petService.deleteById(p1.getPetId());

        assertFalse(petMatchRepository.existsActiveByPet(p2.getPetId()));
    }

    @Test
    void request_ownPet_rejected() throws Exception {
        User owner = createUser("owner", 30.0, 31.0);
        Pet p1 = createPet(owner.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        Pet p2 = createPet(owner.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");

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
        User u2 = createUser("owner2", 30.1, 31.1);
        Pet p2 = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");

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
        Pet near = createPet(createUser("nearpet", 30.1, 31.0).getUserId(),
                PetSpecies.DOG, Gender.FEMALE, "Labrador");
        createPet(createUser("farpet", 32.0, 31.0).getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");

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
        Pet nearer = createPet(createUser("nearer", 30.1, 31.0).getUserId(),
                PetSpecies.DOG, Gender.FEMALE, "Labrador");
        Pet farther = createPet(createUser("farther", 30.7, 31.0).getUserId(),
                PetSpecies.DOG, Gender.FEMALE, "Labrador");

        authAs(owner);
        mockMvc.perform(get("/api/partner/feed").param("petId", myPet.getPetId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].pet.petId").value(nearer.getPetId().toString()))
                .andExpect(jsonPath("$.content[1].pet.petId").value(farther.getPetId().toString()));
    }

    @Test
    void feed_paginatesDistinctPages_andReportsTotal() throws Exception {
        User owner = createUser("pageowner", 30.0, 31.0);
        Pet myPet = createPet(owner.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        Pet near = createPet(createUser("pagenear", 30.1, 31.0).getUserId(),
                PetSpecies.DOG, Gender.FEMALE, "Labrador");
        Pet mid = createPet(createUser("pagemid", 30.4, 31.0).getUserId(),
                PetSpecies.DOG, Gender.FEMALE, "Labrador");
        Pet far = createPet(createUser("pagefar", 30.7, 31.0).getUserId(),
                PetSpecies.DOG, Gender.FEMALE, "Labrador");

        authAs(owner);
        mockMvc.perform(get("/api/partner/feed")
                        .param("petId", myPet.getPetId().toString())
                        .param("page", "0")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].pet.petId").value(near.getPetId().toString()));

        mockMvc.perform(get("/api/partner/feed")
                        .param("petId", myPet.getPetId().toString())
                        .param("page", "1")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].pet.petId").value(mid.getPetId().toString()));

        mockMvc.perform(get("/api/partner/feed")
                        .param("petId", myPet.getPetId().toString())
                        .param("page", "2")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].pet.petId").value(far.getPetId().toString()));
    }

    @Test
    void feed_excludesCandidateWithZeroLocation() throws Exception {
        User owner = createUser("zowner", 30.0, 31.0);
        Pet myPet = createPet(owner.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        createPet(createUser("noloc", 0.0, 0.0).getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");

        authAs(owner);
        mockMvc.perform(get("/api/partner/feed").param("petId", myPet.getPetId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void feed_viewerWithoutLocation_returnsBadRequest() throws Exception {
        User owner = createUser("nolocviewer", 0.0, 0.0);
        Pet myPet = createPet(owner.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");

        authAs(owner);
        mockMvc.perform(get("/api/partner/feed").param("petId", myPet.getPetId().toString()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectRequest_byTarget_setsRejected() throws Exception {
        User u1 = createUser("rejowner1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        User u2 = createUser("rejowner2", 30.1, 31.1);
        Pet p2 = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");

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
                u1.getUserId(), PartnerRequestStatus.PENDING).size());
        assertEquals(0, petMatchRepository.count());
    }

    @Test
    void rejectRequest_byNonTarget_forbidden() throws Exception {
        User u1 = createUser("rej2owner1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        Pet p2 = createPet(createUser("rej2owner2", 30.1, 31.1).getUserId(),
                PetSpecies.DOG, Gender.FEMALE, "Labrador");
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
        Pet p2 = createPet(createUser("canowner2", 30.1, 31.1).getUserId(),
                PetSpecies.DOG, Gender.FEMALE, "Labrador");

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
                u1.getUserId(), PartnerRequestStatus.PENDING).size());
    }

    @Test
    void deletingPet_cancelsItsPendingRequests() throws Exception {
        User u1 = createUser("delreqowner1", 30.0, 31.0);
        Pet p1 = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        Pet p2 = createPet(createUser("delreqowner2", 30.1, 31.1).getUserId(),
                PetSpecies.DOG, Gender.FEMALE, "Labrador");

        authAs(u1);
        mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(p1.getPetId(), p2.getPetId()))))
                .andExpect(status().isCreated());
        assertEquals(1, requestRepository.findByFromOwnerIdAndStatusOrderByCreatedAtDesc(
                u1.getUserId(), PartnerRequestStatus.PENDING).size());

        petService.deleteById(p1.getPetId());

        assertEquals(0, requestRepository.findByFromOwnerIdAndStatusOrderByCreatedAtDesc(
                u1.getUserId(), PartnerRequestStatus.PENDING).size());
    }

    @Test
    void block_cancelsOnlyPendingPartnerRequestsBetweenOwners() throws Exception {
        User u1 = createUser("blockowner1", 30.0, 31.0);
        User u2 = createUser("blockowner2", 30.1, 31.1);
        User u3 = createUser("blockowner3", 30.2, 31.2);

        Pet u1Male = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        Pet u1Female = createPet(u1.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        Pet u1OtherMale = createPet(u1.getUserId(), PetSpecies.DOG, Gender.MALE, "Poodle");
        Pet u2Female = createPet(u2.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Labrador");
        Pet u2Male = createPet(u2.getUserId(), PetSpecies.DOG, Gender.MALE, "Labrador");
        Pet u3Female = createPet(u3.getUserId(), PetSpecies.DOG, Gender.FEMALE, "Poodle");

        UUID u1ToU2 = createPartnerRequest(u1, u1Male, u2Female);
        UUID u2ToU1 = createPartnerRequest(u2, u2Male, u1Female);
        UUID unrelated = createPartnerRequest(u1, u1OtherMale, u3Female);

        authAs(u1);
        mockMvc.perform(post("/api/friends/block/{userId}", u2.getUserId()))
                .andExpect(status().isCreated());

        assertEquals(PartnerRequestStatus.CANCELLED,
                requestRepository.findById(u1ToU2).orElseThrow().getStatus());
        assertEquals(PartnerRequestStatus.CANCELLED,
                requestRepository.findById(u2ToU1).orElseThrow().getStatus());
        assertEquals(PartnerRequestStatus.PENDING,
                requestRepository.findById(unrelated).orElseThrow().getStatus());
    }
}
