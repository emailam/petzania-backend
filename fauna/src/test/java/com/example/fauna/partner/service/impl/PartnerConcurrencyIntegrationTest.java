package com.example.fauna.partner.service.impl;

import com.example.fauna.notification.model.enums.NotificationType;
import com.example.fauna.notification.repository.NotificationRepository;
import com.example.fauna.partner.model.dto.CreatePartnerRequestDTO;
import com.example.fauna.partner.model.entity.PetMatch;
import com.example.fauna.partner.model.enums.PartnerRequestStatus;
import com.example.fauna.partner.model.exception.PartnerRequestNotAllowed;
import com.example.fauna.partner.model.exception.PetAlreadyMatched;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.partner.repository.PetPartnerRequestRepository;
import com.example.fauna.partner.service.contract.IMatchmakingService;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.SpyBean;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

class PartnerConcurrencyIntegrationTest extends IntegrationTestBase {

    @Autowired private IMatchmakingService matchmakingService;
    @Autowired private UserRepository userRepository;
    @Autowired private PetRepository petRepository;
    @Autowired private PetMatchRepository matchRepository;
    @Autowired private NotificationRepository notificationRepository;

    @SpyBean private PetPartnerRequestRepository requestRepository;

    @Test
    void simultaneousCompetingAccepts_allowExactlyOneMatchForSharedPet() throws Exception {
        User owner1 = createUser("race-owner-1");
        User owner2 = createUser("race-owner-2");
        User owner3 = createUser("race-owner-3");

        List<Pet> pets = List.of(
                        createPet(owner1, "race-pet-1"),
                        createPet(owner2, "race-pet-2"),
                        createPet(owner3, "race-pet-3"))
                .stream()
                .sorted(Comparator.comparing(Pet::getPetId))
                .toList();
        Pet lowerPet = pets.get(0);
        Pet sharedPet = pets.get(1);
        Pet higherPet = pets.get(2);

        sharedPet.setGender(Gender.MALE);
        lowerPet.setGender(Gender.FEMALE);
        higherPet.setGender(Gender.FEMALE);
        petRepository.saveAll(List.of(lowerPet, sharedPet, higherPet));

        UUID lowerRequestId = matchmakingService.createRequest(
                sharedPet.getUserId(), new CreatePartnerRequestDTO(sharedPet.getPetId(), lowerPet.getPetId()))
                .getRequestId();
        UUID higherRequestId = matchmakingService.createRequest(
                sharedPet.getUserId(), new CreatePartnerRequestDTO(sharedPet.getPetId(), higherPet.getPetId()))
                .getRequestId();

        installProjectionBarrier(Map.of(
                lowerRequestId, new RequestPetIdsSnapshot(sharedPet.getPetId(), lowerPet.getPetId()),
                higherRequestId, new RequestPetIdsSnapshot(sharedPet.getPetId(), higherPet.getPetId())), 2);

        List<Attempt> attempts = runConcurrently(
                () -> matchmakingService.acceptRequest(lowerPet.getUserId(), lowerRequestId),
                () -> matchmakingService.acceptRequest(higherPet.getUserId(), higherRequestId));

        assertOneSuccessAndOneControlledFailure(attempts);
        assertEquals(1, matchRepository.findActiveByPet(sharedPet.getPetId()).size());
        assertEquals(1, matchRepository.findAll().stream().filter(PetMatch::isActive).count());

        Set<PartnerRequestStatus> statuses = new HashSet<>(List.of(
                requestRepository.findById(lowerRequestId).orElseThrow().getStatus(),
                requestRepository.findById(higherRequestId).orElseThrow().getStatus()));
        assertEquals(Set.of(PartnerRequestStatus.ACCEPTED, PartnerRequestStatus.CANCELLED), statuses);
        assertEquals(2, countNotifications(NotificationType.PET_PARTNER_MATCH));
    }

    @Test
    void simultaneousAcceptsOfSameRequest_createOneMatchAndOneNotificationPair() throws Exception {
        User sender = createUser("double-accept-sender");
        User target = createUser("double-accept-target");
        Pet fromPet = createPet(sender, "double-accept-from");
        Pet toPet = createPet(target, "double-accept-to");
        fromPet.setGender(Gender.MALE);
        toPet.setGender(Gender.FEMALE);
        petRepository.saveAll(List.of(fromPet, toPet));

        UUID requestId = matchmakingService.createRequest(
                sender.getUserId(), new CreatePartnerRequestDTO(fromPet.getPetId(), toPet.getPetId()))
                .getRequestId();
        installProjectionBarrier(Map.of(
                requestId, new RequestPetIdsSnapshot(fromPet.getPetId(), toPet.getPetId())), 2);

        List<Attempt> attempts = runConcurrently(
                () -> matchmakingService.acceptRequest(target.getUserId(), requestId),
                () -> matchmakingService.acceptRequest(target.getUserId(), requestId));

        assertOneSuccessAndOneControlledFailure(attempts);
        assertEquals(PartnerRequestStatus.ACCEPTED,
                requestRepository.findById(requestId).orElseThrow().getStatus());
        assertEquals(1, matchRepository.findActiveByPet(fromPet.getPetId()).size());
        assertEquals(2, countNotifications(NotificationType.PET_PARTNER_MATCH));
    }

    @Test
    void simultaneousAcceptAndReject_leaveOneConsistentTerminalState() throws Exception {
        User sender = createUser("accept-reject-sender");
        User target = createUser("accept-reject-target");
        Pet fromPet = createPet(sender, "accept-reject-from");
        Pet toPet = createPet(target, "accept-reject-to");
        fromPet.setGender(Gender.MALE);
        toPet.setGender(Gender.FEMALE);
        petRepository.saveAll(List.of(fromPet, toPet));

        UUID requestId = matchmakingService.createRequest(
                sender.getUserId(), new CreatePartnerRequestDTO(fromPet.getPetId(), toPet.getPetId()))
                .getRequestId();

        List<Attempt> attempts = runConcurrently(
                () -> matchmakingService.acceptRequest(target.getUserId(), requestId),
                () -> matchmakingService.rejectRequest(target.getUserId(), requestId));

        assertOneSuccessAndOneControlledFailure(attempts);
        PartnerRequestStatus status = requestRepository.findById(requestId).orElseThrow().getStatus();
        long activeMatches = matchRepository.findActiveByPet(fromPet.getPetId()).size();
        long matchNotifications = countNotifications(NotificationType.PET_PARTNER_MATCH);
        if (status == PartnerRequestStatus.ACCEPTED) {
            assertEquals(1, activeMatches);
            assertEquals(2, matchNotifications);
        } else {
            assertEquals(PartnerRequestStatus.REJECTED, status);
            assertEquals(0, activeMatches);
            assertEquals(0, matchNotifications);
        }
    }

    private User createUser(String username) {
        return userRepository.save(User.builder()
                .username(username)
                .email(username + "@example.com")
                .password("Password123#")
                .name(username)
                .verified(true)
                .isBlocked(false)
                .latitude(30.0)
                .longitude(31.0)
                .build());
    }

    private Pet createPet(User owner, String name) {
        return petRepository.save(Pet.builder()
                .name(name)
                .description("friendly")
                .gender(Gender.MALE)
                .dateOfBirth(LocalDate.now().minusYears(2))
                .breed("Labrador")
                .species(PetSpecies.DOG)
                .userId(owner.getUserId())
                .build());
    }

    private void installProjectionBarrier(
            Map<UUID, PetPartnerRequestRepository.RequestPetIds> snapshots,
            int participants) {
        CountDownLatch allCallersReady = new CountDownLatch(participants);
        doAnswer(invocation -> {
            UUID requestId = invocation.getArgument(0);
            PetPartnerRequestRepository.RequestPetIds snapshot = snapshots.get(requestId);
            if (snapshot == null) {
                return Optional.empty();
            }
            allCallersReady.countDown();
            if (!allCallersReady.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("Concurrent accept calls did not reach the lock gate in time");
            }
            return Optional.of(snapshot);
        }).when(requestRepository).findPetIdsById(any(UUID.class));
    }

    @SafeVarargs
    private List<Attempt> runConcurrently(Supplier<?>... actions) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(actions.length);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Attempt>> futures = Arrays.stream(actions)
                    .map(action -> executor.submit(() -> {
                        if (!start.await(5, TimeUnit.SECONDS)) {
                            return Attempt.failure(new AssertionError("Concurrent actions did not start in time"));
                        }
                        try {
                            return Attempt.success(action.get());
                        } catch (Throwable failure) {
                            return Attempt.failure(failure);
                        }
                    }))
                    .toList();
            start.countDown();
            return futures.stream().map(future -> {
                try {
                    return future.get(15, TimeUnit.SECONDS);
                } catch (Exception failure) {
                    return Attempt.failure(failure);
                }
            }).toList();
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS), "Concurrency executor did not terminate");
        }
    }

    private void assertOneSuccessAndOneControlledFailure(List<Attempt> attempts) {
        assertEquals(2, attempts.size());
        assertEquals(1, attempts.stream().filter(attempt -> attempt.failure() == null).count(),
                () -> describeAttempts(attempts));
        List<Throwable> failures = attempts.stream()
                .map(Attempt::failure)
                .filter(java.util.Objects::nonNull)
                .toList();
        assertEquals(1, failures.size(), () -> describeAttempts(attempts));
        Throwable failure = failures.getFirst();
        assertTrue(failure instanceof PartnerRequestNotAllowed || failure instanceof PetAlreadyMatched,
                () -> "Expected a controlled partner conflict but got " + failure);
        attempts.stream().filter(attempt -> attempt.failure() == null)
                .forEach(attempt -> assertNotNull(attempt.result()));
    }

    private long countNotifications(NotificationType type) {
        return notificationRepository.findAll().stream()
                .filter(notification -> notification.getType() == type)
                .count();
    }

    private String describeAttempts(List<Attempt> attempts) {
        return attempts.stream()
                .map(attempt -> attempt.failure() == null
                        ? "success"
                        : attempt.failure().getClass().getSimpleName() + ": " + attempt.failure().getMessage())
                .collect(Collectors.joining(", "));
    }

    private record Attempt(Object result, Throwable failure) {
        private static Attempt success(Object result) {
            return new Attempt(result, null);
        }

        private static Attempt failure(Throwable failure) {
            return new Attempt(null, failure);
        }
    }

    private record RequestPetIdsSnapshot(UUID fromPetId, UUID toPetId)
            implements PetPartnerRequestRepository.RequestPetIds {
        @Override
        public UUID getFromPetId() {
            return fromPetId;
        }

        @Override
        public UUID getToPetId() {
            return toPetId;
        }
    }
}
