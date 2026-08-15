package com.example.fauna.partner.controller;

import com.example.fauna.notification.model.enums.NotificationType;
import com.example.fauna.notification.repository.NotificationRepository;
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
import com.example.fauna.user.service.impl.UserDeletionOrchestrator;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc(addFilters = false)
class PartnerApiContractIntegrationTests extends IntegrationTestBase {

    @Autowired private UserRepository userRepository;
    @Autowired private PetRepository petRepository;
    @Autowired private PetPartnerRequestRepository requestRepository;
    @Autowired private PetMatchRepository matchRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private IPetService petService;
    @Autowired private UserDeletionOrchestrator userDeletionOrchestrator;
    @PersistenceContext private EntityManager entityManager;

    @Test
    void removedRequestManagementEndpoints_returnNotFound() throws Exception {
        User user = createUser("removed-endpoints", 30.0, 31.0);
        authAs(user);

        mockMvc.perform(get("/api/partner/requests/incoming"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/partner/requests/outgoing"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/partner/requests/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void feed_requiresAnExistingOwnedPet() throws Exception {
        User owner = createUser("feed-owner", 30.0, 31.0);
        User stranger = createUser("feed-stranger", 30.0, 31.0);
        Pet pet = createPet(owner, "owned-pet", Gender.MALE, "Labrador", 2, "friendly");

        authAs(stranger);
        mockMvc.perform(get("/api/partner/feed").param("petId", pet.getPetId().toString()))
                .andExpect(status().isForbidden());

        authAs(owner);
        mockMvc.perform(get("/api/partner/feed").param("petId", UUID.randomUUID().toString()))
                .andExpect(status().isNotFound());
    }

    @Test
    void feed_excludesOwnPetsAndPendingPairInBothDirections() throws Exception {
        User ownerA = createUser("pending-owner-a", 30.0, 31.0);
        User ownerB = createUser("pending-owner-b", 30.1, 31.0);
        Pet petA = createPet(ownerA, "pending-a", Gender.MALE, "Labrador", 2, "friendly");
        Pet ownCompatiblePet = createPet(ownerA, "own-compatible", Gender.FEMALE, "Labrador", 2, "friendly");
        Pet petB = createPet(ownerB, "pending-b", Gender.FEMALE, "Labrador", 2, "friendly");

        authAs(ownerA);
        mockMvc.perform(get("/api/partner/feed").param("petId", petA.getPetId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].pet.petId", hasItem(petB.getPetId().toString())))
                .andExpect(jsonPath("$.content[*].pet.petId", not(hasItem(ownCompatiblePet.getPetId().toString()))));

        createRequest(ownerA, petA, petB);

        mockMvc.perform(get("/api/partner/feed").param("petId", petA.getPetId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].pet.petId", not(hasItem(petB.getPetId().toString()))));

        authAs(ownerB);
        mockMvc.perform(get("/api/partner/feed").param("petId", petB.getPetId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].pet.petId", not(hasItem(petA.getPetId().toString()))));
    }

    @Test
    void feed_ranksBreedThenAgeThenDescriptionBonusesAtEqualDistance() throws Exception {
        User viewerOwner = createUser("score-viewer", 30.0, 31.0);
        Pet viewer = createPet(
                viewerOwner, "score-viewer-pet", Gender.MALE, "Labrador", 2, "friendly playful dog");

        Pet breedBonus = createPet(
                createUser("score-breed", 30.0, 31.0),
                "breed-bonus", Gender.FEMALE, "Labrador", 20, null);
        Pet ageBonus = createPet(
                createUser("score-age", 30.0, 31.0),
                "age-bonus", Gender.FEMALE, "Poodle", 2, null);
        Pet descriptionBonus = createPet(
                createUser("score-description", 30.0, 31.0),
                "description-bonus", Gender.FEMALE, "Poodle", 20, "friendly playful dog");

        authAs(viewerOwner);
        mockMvc.perform(get("/api/partner/feed")
                        .param("petId", viewer.getPetId().toString())
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].pet.petId", contains(
                        breedBonus.getPetId().toString(),
                        ageBonus.getPetId().toString(),
                        descriptionBonus.getPetId().toString())));
    }

    @Test
    void createRequest_rejectsInvalidIdsAndUnownedSourceWithoutSideEffects() throws Exception {
        User owner = createUser("request-owner", 30.0, 31.0);
        User stranger = createUser("request-stranger", 30.1, 31.0);
        Pet source = createPet(owner, "request-source", Gender.MALE, "Labrador", 2, "friendly");
        Pet target = createPet(stranger, "request-target", Gender.FEMALE, "Labrador", 2, "friendly");

        authAs(owner);
        mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotAcceptable());
        mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(source.getPetId(), UUID.randomUUID()))))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(UUID.randomUUID(), target.getPetId()))))
                .andExpect(status().isNotFound());

        authAs(stranger);
        mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(source.getPetId(), target.getPetId()))))
                .andExpect(status().isForbidden());

        assertEquals(0, requestRepository.count());
        assertTrue(notificationRepository.findAll().stream()
                .noneMatch(notification -> notification.getType() == NotificationType.PET_PARTNER_REQUEST));
    }

    @Test
    void createRequest_rejectsSequentialDuplicateInEitherDirection() throws Exception {
        User ownerA = createUser("duplicate-owner-a", 30.0, 31.0);
        User ownerB = createUser("duplicate-owner-b", 30.1, 31.0);
        Pet petA = createPet(ownerA, "duplicate-a", Gender.MALE, "Labrador", 2, "friendly");
        Pet petB = createPet(ownerB, "duplicate-b", Gender.FEMALE, "Labrador", 2, "friendly");

        UUID requestId = createRequest(ownerA, petA, petB);

        authAs(ownerA);
        postRequest(petA, petB).andExpect(status().isBadRequest());
        authAs(ownerB);
        postRequest(petB, petA).andExpect(status().isBadRequest());

        assertEquals(1, requestRepository.count());
        assertEquals(PartnerRequestStatus.PENDING,
                requestRepository.findById(requestId).orElseThrow().getStatus());
    }

    @Test
    void createRequest_whenTargetAlreadyMatched_returnsConflict() throws Exception {
        User sender = createUser("target-matched-sender", 30.0, 31.0);
        User targetOwner = createUser("target-matched-owner", 30.1, 31.0);
        User existingPartnerOwner = createUser("target-existing-owner", 30.2, 31.0);
        Pet source = createPet(sender, "target-matched-source", Gender.MALE, "Labrador", 2, "friendly");
        Pet target = createPet(targetOwner, "target-matched-target", Gender.FEMALE, "Labrador", 2, "friendly");
        Pet existingPartner = createPet(
                existingPartnerOwner, "target-existing-partner", Gender.MALE, "Labrador", 2, "friendly");
        saveActiveMatch(target, existingPartner);

        authAs(sender);
        postRequest(source, target).andExpect(status().isConflict());
        assertEquals(0, requestRepository.count());
    }

    @Test
    void acceptAndReject_enforceOwnerExistenceAndTerminalState() throws Exception {
        User sender = createUser("state-sender", 30.0, 31.0);
        User target = createUser("state-target", 30.1, 31.0);
        User stranger = createUser("state-stranger", 30.2, 31.0);
        Pet fromPet = createPet(sender, "state-from", Gender.MALE, "Labrador", 2, "friendly");
        Pet toPet = createPet(target, "state-to", Gender.FEMALE, "Labrador", 2, "friendly");
        UUID requestId = createRequest(sender, fromPet, toPet);

        authAs(stranger);
        mockMvc.perform(post("/api/partner/requests/{id}/accept", requestId))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/partner/requests/{id}/reject", requestId))
                .andExpect(status().isForbidden());
        assertEquals(PartnerRequestStatus.PENDING,
                requestRepository.findById(requestId).orElseThrow().getStatus());

        authAs(target);
        mockMvc.perform(post("/api/partner/requests/{id}/accept", UUID.randomUUID()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/partner/requests/{id}/reject", requestId))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/partner/requests/{id}/accept", requestId))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/partner/requests/{id}/reject", requestId))
                .andExpect(status().isBadRequest());

        assertEquals(PartnerRequestStatus.REJECTED,
                requestRepository.findById(requestId).orElseThrow().getStatus());
        assertEquals(0, matchRepository.count());
    }

    @Test
    void matches_areOrientedPerOwner_andProtectedFromStrangersAndRepeatedEnd() throws Exception {
        User ownerA = createUser("match-owner-a", 30.0, 31.0);
        User ownerB = createUser("match-owner-b", 30.1, 31.0);
        User stranger = createUser("match-stranger", 30.2, 31.0);
        Pet petA = createPet(ownerA, "match-a", Gender.MALE, "Labrador", 2, "friendly");
        Pet petB = createPet(ownerB, "match-b", Gender.FEMALE, "Labrador", 2, "friendly");
        UUID requestId = createRequest(ownerA, petA, petB);

        authAs(ownerB);
        mockMvc.perform(post("/api/partner/requests/{id}/accept", requestId))
                .andExpect(status().isOk());

        authAs(ownerA);
        String ownerAMatches = mockMvc.perform(get("/api/partner/matches")
                        .param("petId", petA.getPetId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].myPetId").value(petA.getPetId().toString()))
                .andExpect(jsonPath("$[0].partnerPet.petId").value(petB.getPetId().toString()))
                .andExpect(jsonPath("$[0].partnerOwnerId").value(ownerB.getUserId().toString()))
                .andReturn().getResponse().getContentAsString();
        UUID matchId = UUID.fromString(objectMapper.readTree(ownerAMatches).get(0).get("matchId").asText());

        authAs(ownerB);
        mockMvc.perform(get("/api/partner/matches").param("petId", petB.getPetId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].myPetId").value(petB.getPetId().toString()))
                .andExpect(jsonPath("$[0].partnerPet.petId").value(petA.getPetId().toString()))
                .andExpect(jsonPath("$[0].partnerOwnerId").value(ownerA.getUserId().toString()));

        authAs(stranger);
        mockMvc.perform(get("/api/partner/matches").param("petId", petA.getPetId().toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/partner/matches/{id}/end", matchId))
                .andExpect(status().isForbidden());

        authAs(ownerA);
        mockMvc.perform(post("/api/partner/matches/{id}/end", UUID.randomUUID()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/partner/matches/{id}/end", matchId))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/partner/matches/{id}/end", matchId))
                .andExpect(status().isBadRequest());
        assertFalse(matchRepository.findById(matchId).orElseThrow().isActive());
    }

    @Test
    void cacheReflectsRequestRejectAcceptAndEndWithoutManualRefresh() throws Exception {
        User ownerA = createUser("cache-owner-a", 30.0, 31.0);
        User ownerB = createUser("cache-owner-b", 30.1, 31.0);
        Pet petA = createPet(ownerA, "cache-a", Gender.MALE, "Labrador", 2, "friendly");
        Pet petB = createPet(ownerB, "cache-b", Gender.FEMALE, "Labrador", 2, "friendly");

        authAs(ownerA);
        assertFeedContains(petA, petB);

        UUID rejectedRequestId = createRequest(ownerA, petA, petB);
        assertFeedDoesNotContain(petA, petB);

        authAs(ownerB);
        mockMvc.perform(post("/api/partner/requests/{id}/reject", rejectedRequestId))
                .andExpect(status().isOk());
        authAs(ownerA);
        assertFeedContains(petA, petB);

        UUID acceptedRequestId = createRequest(ownerA, petA, petB);
        authAs(ownerB);
        mockMvc.perform(post("/api/partner/requests/{id}/accept", acceptedRequestId))
                .andExpect(status().isOk());

        authAs(ownerA);
        mockMvc.perform(get("/api/partner/feed").param("petId", petA.getPetId().toString()))
                .andExpect(status().isConflict());
        String matches = mockMvc.perform(get("/api/partner/matches").param("petId", petA.getPetId().toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        UUID matchId = UUID.fromString(objectMapper.readTree(matches).get(0).get("matchId").asText());

        mockMvc.perform(post("/api/partner/matches/{id}/end", matchId))
                .andExpect(status().isOk());
        assertFeedContains(petA, petB);
    }

    @Test
    void deletingTargetPet_cancelsItsRequestAndPreservesUnrelatedRequest() throws Exception {
        User ownerA = createUser("delete-target-a", 30.0, 31.0);
        User ownerB = createUser("delete-target-b", 30.1, 31.0);
        User ownerC = createUser("delete-target-c", 30.2, 31.0);
        User ownerD = createUser("delete-target-d", 30.3, 31.0);
        Pet petA = createPet(ownerA, "delete-target-from", Gender.MALE, "Labrador", 2, "friendly");
        Pet petB = createPet(ownerB, "delete-target-to", Gender.FEMALE, "Labrador", 2, "friendly");
        Pet petC = createPet(ownerC, "delete-unrelated-from", Gender.MALE, "Labrador", 2, "friendly");
        Pet petD = createPet(ownerD, "delete-unrelated-to", Gender.FEMALE, "Labrador", 2, "friendly");
        UUID affectedRequestId = createRequest(ownerA, petA, petB);
        UUID unrelatedRequestId = createRequest(ownerC, petC, petD);

        petService.deleteById(petB.getPetId());

        assertEquals(PartnerRequestStatus.CANCELLED,
                requestRepository.findById(affectedRequestId).orElseThrow().getStatus());
        assertEquals(PartnerRequestStatus.PENDING,
                requestRepository.findById(unrelatedRequestId).orElseThrow().getStatus());
        assertTrue(petRepository.findById(petB.getPetId()).isEmpty());
    }

    @Test
    @Transactional
    void deletingUser_cleansAllPartnerStateAndPreservesUnrelatedState() throws Exception {
        User deletedOwner = createUser("delete-user-owner", 30.0, 31.0);
        User ownerB = createUser("delete-user-b", 30.1, 31.0);
        User ownerC = createUser("delete-user-c", 30.2, 31.0);
        User ownerD = createUser("delete-user-d", 30.3, 31.0);

        Pet deletedMale = createPet(deletedOwner, "deleted-male", Gender.MALE, "Labrador", 2, "friendly");
        Pet deletedFemale = createPet(deletedOwner, "deleted-female", Gender.FEMALE, "Labrador", 2, "friendly");
        Pet deletedMatched = createPet(deletedOwner, "deleted-matched", Gender.MALE, "Labrador", 2, "friendly");
        Pet petBFemale = createPet(ownerB, "b-female", Gender.FEMALE, "Labrador", 2, "friendly");
        Pet petBUnrelatedFemale = createPet(ownerB, "b-unrelated-female", Gender.FEMALE, "Labrador", 2, "friendly");
        Pet petCMale = createPet(ownerC, "c-male", Gender.MALE, "Labrador", 2, "friendly");
        Pet petCUnrelatedRequestMale = createPet(
                ownerC, "c-unrelated-request-male", Gender.MALE, "Labrador", 2, "friendly");
        Pet petCUnrelatedMatchedMale = createPet(
                ownerC, "c-unrelated-matched-male", Gender.MALE, "Labrador", 2, "friendly");
        Pet petDFemale = createPet(ownerD, "d-female", Gender.FEMALE, "Labrador", 2, "friendly");
        Pet petDMatchedFemale = createPet(ownerD, "d-matched-female", Gender.FEMALE, "Labrador", 2, "friendly");

        UUID outgoingRequestId = createRequest(deletedOwner, deletedMale, petBFemale);
        UUID incomingRequestId = createRequest(ownerC, petCMale, deletedFemale);
        UUID unrelatedRequestId = createRequest(ownerC, petCUnrelatedRequestMale, petBUnrelatedFemale);
        PetMatch affectedMatch = saveActiveMatch(deletedMatched, petDFemale);
        PetMatch unrelatedMatch = saveActiveMatch(petCUnrelatedMatchedMale, petDMatchedFemale);

        userDeletionOrchestrator.softDeleteUserData(deletedOwner.getUserId());
        entityManager.flush();
        entityManager.clear();

        assertEquals(PartnerRequestStatus.CANCELLED,
                requestRepository.findById(outgoingRequestId).orElseThrow().getStatus());
        assertEquals(PartnerRequestStatus.CANCELLED,
                requestRepository.findById(incomingRequestId).orElseThrow().getStatus());
        assertEquals(PartnerRequestStatus.PENDING,
                requestRepository.findById(unrelatedRequestId).orElseThrow().getStatus());
        assertFalse(matchRepository.findById(affectedMatch.getId()).orElseThrow().isActive());
        assertTrue(matchRepository.findById(unrelatedMatch.getId()).orElseThrow().isActive());
        assertTrue(petRepository.findByUserId(deletedOwner.getUserId()).isEmpty());
    }

    private User createUser(String username, double latitude, double longitude) {
        return userRepository.save(User.builder()
                .username(username)
                .email(username + "@example.com")
                .password("Password123#")
                .name(username)
                .verified(true)
                .isBlocked(false)
                .latitude(latitude)
                .longitude(longitude)
                .build());
    }

    private Pet createPet(User owner, String name, Gender gender, String breed, int ageYears, String description) {
        return petRepository.save(Pet.builder()
                .name(name)
                .description(description)
                .gender(gender)
                .dateOfBirth(LocalDate.now().minusYears(ageYears))
                .breed(breed)
                .species(PetSpecies.DOG)
                .userId(owner.getUserId())
                .build());
    }

    private void authAs(User user) {
        UserPrincipal principal = new UserPrincipal(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private UUID createRequest(User sender, Pet fromPet, Pet toPet) throws Exception {
        authAs(sender);
        String body = postRequest(fromPet, toPet)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(body).get("requestId").asText());
    }

    private org.springframework.test.web.servlet.ResultActions postRequest(Pet fromPet, Pet toPet) throws Exception {
        return mockMvc.perform(post("/api/partner/requests")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                        new CreatePartnerRequestDTO(fromPet.getPetId(), toPet.getPetId()))));
    }

    private PetMatch saveActiveMatch(Pet pet1, Pet pet2) {
        UUID petAId = pet1.getPetId().compareTo(pet2.getPetId()) <= 0 ? pet1.getPetId() : pet2.getPetId();
        UUID petBId = pet1.getPetId().compareTo(pet2.getPetId()) <= 0 ? pet2.getPetId() : pet1.getPetId();
        return matchRepository.save(PetMatch.builder().petAId(petAId).petBId(petBId).build());
    }

    private void assertFeedContains(Pet viewer, Pet candidate) throws Exception {
        mockMvc.perform(get("/api/partner/feed").param("petId", viewer.getPetId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].pet.petId", hasItem(candidate.getPetId().toString())));
    }

    private void assertFeedDoesNotContain(Pet viewer, Pet candidate) throws Exception {
        mockMvc.perform(get("/api/partner/feed").param("petId", viewer.getPetId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].pet.petId", not(hasItem(candidate.getPetId().toString()))));
    }
}
