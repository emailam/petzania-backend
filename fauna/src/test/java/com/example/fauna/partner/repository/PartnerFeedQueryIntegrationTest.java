package com.example.fauna.partner.repository;

import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDate;
import java.time.Period;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PartnerFeedQueryIntegrationTest extends IntegrationTestBase {

    private static final int MAX_DISTANCE_KM = 100;

    @Autowired private UserRepository userRepository;
    @Autowired private PetRepository petRepository;

    @Test
    void feedQuery_excludesSoftDeletedPetsAndOwners() {
        User viewerOwner = createUser("deleted-viewer", 30.0, 31.0);
        Pet viewer = createPet(viewerOwner, "deleted-viewer-pet", Gender.MALE);

        Pet liveCandidate = createPet(
                createUser("live-candidate-owner", 30.1, 31.0), "live-candidate", Gender.FEMALE);
        Pet deletedCandidate = createPet(
                createUser("deleted-candidate-owner", 30.1, 31.0), "deleted-candidate", Gender.FEMALE);
        User deletedOwner = createUser("deleted-owner", 30.1, 31.0);
        createPet(deletedOwner, "deleted-owner-candidate", Gender.FEMALE);

        jdbcTemplate.update("UPDATE pets SET deleted_at = NOW() WHERE pet_id = ?", deletedCandidate.getPetId());
        jdbcTemplate.update("UPDATE users SET deleted_at = NOW() WHERE user_id = ?", deletedOwner.getUserId());

        assertEquals(List.of(liveCandidate.getPetId()), rankedIds(viewer, viewerOwner, 20, 0));
        assertEquals(1, candidateCount(viewer, viewerOwner));
    }

    @Test
    void feedQuery_enforcesNonNullCoordinatesAndOnlyTreatsZeroZeroAsMissing() {
        User viewerOwner = createUser("location-viewer", 0.1, 0.1);
        Pet viewer = createPet(viewerOwner, "location-viewer-pet", Gender.MALE);

        User missingLocationOwner = createUser("missing-location-owner", 0.0, 0.0);
        createPet(missingLocationOwner, "missing-location-candidate", Gender.FEMALE);
        Pet equatorCandidate = createPet(
                createUser("equator-owner", 0.0, 0.1), "equator-candidate", Gender.FEMALE);
        Pet primeMeridianCandidate = createPet(
                createUser("prime-meridian-owner", 0.1, 0.0), "prime-meridian-candidate", Gender.FEMALE);

        assertThrows(DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        "UPDATE users SET latitude = NULL WHERE user_id = ?", missingLocationOwner.getUserId()));

        List<UUID> ids = rankedIds(viewer, viewerOwner, 20, 0);
        assertEquals(Set.of(equatorCandidate.getPetId(), primeMeridianCandidate.getPetId()), Set.copyOf(ids));
        assertEquals(2, ids.size());
        assertEquals(2, candidateCount(viewer, viewerOwner));
    }

    @Test
    void feedQuery_includesCandidateJustInsideDistanceLimitAndExcludesJustOutside() {
        User viewerOwner = createUser("boundary-viewer", 30.0, 31.0);
        Pet viewer = createPet(viewerOwner, "boundary-viewer-pet", Gender.MALE);

        Pet insideCandidate = createPet(
                createUser("inside-boundary-owner", 30.89, 31.0), "inside-boundary", Gender.FEMALE);
        createPet(createUser("outside-boundary-owner", 30.91, 31.0), "outside-boundary", Gender.FEMALE);

        assertEquals(List.of(insideCandidate.getPetId()), rankedIds(viewer, viewerOwner, 20, 0));
        assertEquals(1, candidateCount(viewer, viewerOwner));
    }

    @Test
    void feedQuery_equalScoresUseStablePetIdOrderingAcrossPages() {
        User viewerOwner = createUser("tie-viewer", 30.0, 31.0);
        Pet viewer = createPet(viewerOwner, "tie-viewer-pet", Gender.MALE);

        List<UUID> expectedOrder = List.of(
                        createPet(createUser("tie-owner-a", 30.1, 31.0), "tie-a", Gender.FEMALE).getPetId(),
                        createPet(createUser("tie-owner-b", 30.1, 31.0), "tie-b", Gender.FEMALE).getPetId(),
                        createPet(createUser("tie-owner-c", 30.1, 31.0), "tie-c", Gender.FEMALE).getPetId())
                .stream()
                .sorted(Comparator.comparing(UUID::toString))
                .toList();

        List<UUID> fullPage = rankedIds(viewer, viewerOwner, 10, 0);
        List<UUID> paged = List.of(
                rankedIds(viewer, viewerOwner, 1, 0).getFirst(),
                rankedIds(viewer, viewerOwner, 1, 1).getFirst(),
                rankedIds(viewer, viewerOwner, 1, 2).getFirst());

        assertEquals(expectedOrder, fullPage);
        assertEquals(expectedOrder, paged);
        assertTrue(rankedIds(viewer, viewerOwner, 1, 3).isEmpty());
        assertEquals(3, candidateCount(viewer, viewerOwner));
    }

    private User createUser(String username, double latitude, double longitude) {
        return userRepository.save(User.builder()
                .username(username)
                .email(username + "@example.com")
                .password(DEFAULT_PASSWORD)
                .name(username)
                .verified(true)
                .isBlocked(false)
                .latitude(latitude)
                .longitude(longitude)
                .build());
    }

    private Pet createPet(User owner, String name, Gender gender) {
        return petRepository.save(Pet.builder()
                .name(name)
                .description("friendly playful")
                .gender(gender)
                .dateOfBirth(LocalDate.now().minusYears(2))
                .breed("Labrador")
                .species(PetSpecies.DOG)
                .userId(owner.getUserId())
                .build());
    }

    private List<UUID> rankedIds(Pet viewer, User viewerOwner, int limit, int offset) {
        return petRepository.findRankedPartnerCandidateIds(
                viewer.getPetId(),
                viewerOwner.getUserId(),
                viewer.getSpecies().name(),
                viewer.getGender().name(),
                viewer.getBreed(),
                viewerOwner.getLatitude(),
                viewerOwner.getLongitude(),
                Period.between(viewer.getDateOfBirth(), LocalDate.now()).getYears(),
                MAX_DISTANCE_KM,
                viewer.getDescription(),
                limit,
                offset);
    }

    private long candidateCount(Pet viewer, User viewerOwner) {
        return petRepository.countRankedPartnerCandidates(
                viewer.getPetId(),
                viewerOwner.getUserId(),
                viewer.getSpecies().name(),
                viewer.getGender().name(),
                viewerOwner.getLatitude(),
                viewerOwner.getLongitude(),
                MAX_DISTANCE_KM);
    }
}
