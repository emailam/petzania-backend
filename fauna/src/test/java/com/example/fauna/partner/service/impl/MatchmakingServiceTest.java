package com.example.fauna.partner.service.impl;

import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna.notification.service.impl.NotificationPublisher;
import com.example.fauna.partner.model.dto.CreatePartnerRequestDTO;
import com.example.fauna.partner.model.dto.PartnerRequestDTO;
import com.example.fauna.partner.model.dto.PetMatchDTO;
import com.example.fauna.partner.model.entity.PetMatch;
import com.example.fauna.partner.model.entity.PetPartnerRequest;
import com.example.fauna.partner.model.enums.PartnerRequestStatus;
import com.example.fauna.partner.model.exception.PartnerRequestNotAllowed;
import com.example.fauna.partner.model.exception.PetAlreadyMatched;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.partner.repository.PetPartnerRequestRepository;
import com.example.fauna.partner.service.contract.IMatchmakingConversionService;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.social.model.exception.SocialBlockingExist;
import com.example.fauna.social.util.BlockGuard;
import com.example.fauna.user.model.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MatchmakingServiceTest {

    @Mock private PetRepository petRepository;
    @Mock private com.example.fauna.user.repository.UserRepository userRepository;
    @Mock private PetPartnerRequestRepository requestRepository;
    @Mock private PetMatchRepository matchRepository;
    @Mock private BlockGuard blockGuard;
    @Mock private NotificationPublisher notificationPublisher;
    @Mock private IMatchmakingConversionService conversionService;
    @Mock private PartnerFeedCache feedCache;
    @InjectMocks private MatchmakingService matchmakingService;

    private final UUID u1 = UUID.randomUUID();
    private final UUID u2 = UUID.randomUUID();
    private final UUID p1 = UUID.randomUUID();
    private final UUID p2 = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    private Pet pet(UUID petId, UUID ownerId, PetSpecies species, Gender gender, String name) {
        return Pet.builder()
                .petId(petId)
                .userId(ownerId)
                .species(species)
                .gender(gender)
                .name(name)
                .breed("Labrador")
                .dateOfBirth(LocalDate.now().minusYears(2))
                .description("friendly")
                .build();
    }

    private CreatePartnerRequestDTO req(UUID from, UUID to) {
        return new CreatePartnerRequestDTO(from, to);
    }

    @Test
    void getFeed_matchedViewer_throws() {
        when(petRepository.findById(p1)).thenReturn(Optional.of(pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex")));
        when(matchRepository.existsActiveByPet(p1)).thenReturn(true);

        assertThrows(PetAlreadyMatched.class,
                () -> matchmakingService.getFeed(u1, p1, 0, 20, false));
        verify(feedCache, never()).rankedCandidateIds(any(), any(), any(), any(), any(), anyDouble(), anyDouble(), anyInt(), anyInt(), any(), anyInt(), anyInt());
    }

    @Test
    void getFeed_singleViewer_usesDescriptionForRanking() {
        Pet viewerPet = pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex");
        User viewer = User.builder().userId(u1).latitude(30.0).longitude(31.0).build();
        when(petRepository.findById(p1)).thenReturn(Optional.of(viewerPet));
        when(matchRepository.existsActiveByPet(p1)).thenReturn(false);
        when(userRepository.findById(u1)).thenReturn(Optional.of(viewer));
        when(feedCache.rankedCandidateIds(eq(p1), eq(u1), eq("DOG"), eq("MALE"), eq("Labrador"),
                eq(30.0), eq(31.0), anyInt(), anyInt(), eq("friendly"), eq(0), eq(20)))
                .thenReturn(List.of());
        when(feedCache.countCandidates(eq(p1), eq(u1), eq("DOG"), eq("MALE"),
                eq(30.0), eq(31.0), anyInt())).thenReturn(0L);

        Page<?> page = matchmakingService.getFeed(u1, p1, 0, 20, false);

        assertTrue(page.isEmpty());
        verify(feedCache).rankedCandidateIds(eq(p1), eq(u1), eq("DOG"), eq("MALE"), eq("Labrador"),
                eq(30.0), eq(31.0), anyInt(), anyInt(), eq("friendly"), eq(0), eq(20));
    }

    @Test
    void getFeed_passesLimitOffsetPageToCache() {
        Pet viewerPet = pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex");
        User viewer = User.builder().userId(u1).latitude(30.0).longitude(31.0).build();
        when(petRepository.findById(p1)).thenReturn(Optional.of(viewerPet));
        when(matchRepository.existsActiveByPet(p1)).thenReturn(false);
        when(userRepository.findById(u1)).thenReturn(Optional.of(viewer));
        when(feedCache.rankedCandidateIds(eq(p1), eq(u1), eq("DOG"), eq("MALE"), eq("Labrador"),
                eq(30.0), eq(31.0), anyInt(), anyInt(), eq("friendly"), eq(1), eq(2)))
                .thenReturn(List.of());
        when(feedCache.countCandidates(eq(p1), eq(u1), eq("DOG"), eq("MALE"),
                eq(30.0), eq(31.0), anyInt())).thenReturn(5L);

        Page<?> page = matchmakingService.getFeed(u1, p1, 1, 2, false);

        assertEquals(5, page.getTotalElements());
        assertTrue(page.isEmpty());
        verify(feedCache).rankedCandidateIds(eq(p1), eq(u1), eq("DOG"), eq("MALE"), eq("Labrador"),
                eq(30.0), eq(31.0), anyInt(), anyInt(), eq("friendly"), eq(1), eq(2));
        verify(petRepository, never()).findAllById(any());
    }

    @Test
    void getFeed_loadsPetsForReturnedPageIds() {
        Pet viewerPet = pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex");
        Pet candidate = pet(p2, u2, PetSpecies.DOG, Gender.FEMALE, "Bella");
        User viewer = User.builder().userId(u1).latitude(30.0).longitude(31.0).build();
        User owner = User.builder().userId(u2).latitude(30.1).longitude(31.1).build();
        when(petRepository.findById(p1)).thenReturn(Optional.of(viewerPet));
        when(matchRepository.existsActiveByPet(p1)).thenReturn(false);
        when(userRepository.findById(u1)).thenReturn(Optional.of(viewer));
        when(feedCache.rankedCandidateIds(eq(p1), eq(u1), eq("DOG"), eq("MALE"), eq("Labrador"),
                eq(30.0), eq(31.0), anyInt(), anyInt(), eq("friendly"), eq(0), eq(10)))
                .thenReturn(List.of(p2));
        when(feedCache.countCandidates(eq(p1), eq(u1), eq("DOG"), eq("MALE"),
                eq(30.0), eq(31.0), anyInt())).thenReturn(1L);
        when(petRepository.findAllById(List.of(p2))).thenReturn(List.of(candidate));
        when(userRepository.findAllById(List.of(u2))).thenReturn(List.of(owner));
        when(conversionService.mapToCandidateDTO(eq(candidate), eq(owner), eq(30.0), eq(31.0)))
                .thenReturn(com.example.fauna.partner.model.dto.PartnerCandidateDTO.builder()
                        .distanceKm(1.0)
                        .build());

        Page<?> page = matchmakingService.getFeed(u1, p1, 0, 10, false);

        assertEquals(1, page.getTotalElements());
        assertEquals(1, page.getContent().size());
        verify(petRepository).findAllById(List.of(p2));
    }

    @Test
    void getFeed_refreshTrue_evictsBeforeFetch() {
        Pet viewerPet = pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex");
        User viewer = User.builder().userId(u1).latitude(30.0).longitude(31.0).build();
        when(petRepository.findById(p1)).thenReturn(Optional.of(viewerPet));
        when(matchRepository.existsActiveByPet(p1)).thenReturn(false);
        when(userRepository.findById(u1)).thenReturn(Optional.of(viewer));
        when(feedCache.rankedCandidateIds(any(), any(), any(), any(), any(), anyDouble(), anyDouble(),
                anyInt(), anyInt(), any(), anyInt(), anyInt())).thenReturn(List.of());
        when(feedCache.countCandidates(any(), any(), any(), any(), anyDouble(), anyDouble(), anyInt()))
                .thenReturn(0L);

        matchmakingService.getFeed(u1, p1, 0, 20, true);

        var inOrder = inOrder(feedCache);
        inOrder.verify(feedCache).evictAll();
        inOrder.verify(feedCache).rankedCandidateIds(eq(p1), eq(u1), eq("DOG"), eq("MALE"), eq("Labrador"),
                eq(30.0), eq(31.0), anyInt(), anyInt(), eq("friendly"), eq(0), eq(20));
    }

    @Test
    void createRequest_selfPet_rejected() {
        assertThrows(PartnerRequestNotAllowed.class,
                () -> matchmakingService.createRequest(u1, req(p1, p1)));
    }

    @Test
    void createRequest_notOwnedFromPet_rejected() {
        when(petRepository.findById(p1)).thenReturn(Optional.of(pet(p1, u2, PetSpecies.DOG, Gender.MALE, "Rex")));
        assertThrows(UserAccessDenied.class,
                () -> matchmakingService.createRequest(u1, req(p1, p2)));
    }

    @Test
    void createRequest_onOwnOtherPet_rejected() {
        when(petRepository.findById(p1)).thenReturn(Optional.of(pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex")));
        when(petRepository.findById(p2)).thenReturn(Optional.of(pet(p2, u1, PetSpecies.DOG, Gender.FEMALE, "Bella")));
        assertThrows(PartnerRequestNotAllowed.class,
                () -> matchmakingService.createRequest(u1, req(p1, p2)));
    }

    @Test
    void createRequest_speciesMismatch_rejected() {
        when(petRepository.findById(p1)).thenReturn(Optional.of(pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex")));
        when(petRepository.findById(p2)).thenReturn(Optional.of(pet(p2, u2, PetSpecies.CAT, Gender.FEMALE, "Bella")));
        assertThrows(PartnerRequestNotAllowed.class,
                () -> matchmakingService.createRequest(u1, req(p1, p2)));
    }

    @Test
    void createRequest_sameGender_rejected() {
        when(petRepository.findById(p1)).thenReturn(Optional.of(pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex")));
        when(petRepository.findById(p2)).thenReturn(Optional.of(pet(p2, u2, PetSpecies.DOG, Gender.MALE, "Max")));
        assertThrows(PartnerRequestNotAllowed.class,
                () -> matchmakingService.createRequest(u1, req(p1, p2)));
    }

    @Test
    void createRequest_blocked_rejected() {
        stubValidPair();
        doThrow(new SocialBlockingExist("blocked")).when(blockGuard).assertNotBlocked(u1, u2);
        assertThrows(SocialBlockingExist.class,
                () -> matchmakingService.createRequest(u1, req(p1, p2)));
    }

    @Test
    void createRequest_success_notifiesTarget() {
        stubValidPair();
        PetPartnerRequest saved = PetPartnerRequest.builder()
                .id(UUID.randomUUID())
                .fromPetId(p1)
                .toPetId(p2)
                .fromOwnerId(u1)
                .toOwnerId(u2)
                .status(PartnerRequestStatus.PENDING)
                .build();
        when(requestRepository.save(any())).thenReturn(saved);
        when(conversionService.mapToRequestDTO(any(), any(), any()))
                .thenReturn(PartnerRequestDTO.builder().requestId(saved.getId()).build());

        PartnerRequestDTO dto = matchmakingService.createRequest(u1, req(p1, p2));

        assertNotNull(dto.getRequestId());
        verify(notificationPublisher).sendPartnerRequestNotification(
                eq(u2), eq(u1), eq(saved.getId()), eq(p1), eq("Rex"), eq("Bella"));
        verify(feedCache).evictAll();
    }

    @Test
    void acceptRequest_createsMatch_cancelsOthers_notifies() {
        UUID requestId = UUID.randomUUID();
        PetPartnerRequest pending = PetPartnerRequest.builder()
                .id(requestId)
                .fromPetId(p1)
                .toPetId(p2)
                .fromOwnerId(u1)
                .toOwnerId(u2)
                .status(PartnerRequestStatus.PENDING)
                .build();
        stubLockedRequest(requestId, pending);
        when(matchRepository.existsActiveByPet(p1)).thenReturn(false);
        when(matchRepository.existsActiveByPet(p2)).thenReturn(false);
        when(matchRepository.saveAndFlush(any())).thenAnswer(inv -> {
            PetMatch m = inv.getArgument(0);
            m.setId(UUID.randomUUID());
            return m;
        });
        when(conversionService.mapToRequestDTO(any(), any(), any()))
                .thenReturn(PartnerRequestDTO.builder().requestId(requestId).status(PartnerRequestStatus.ACCEPTED).build());

        PartnerRequestDTO result = matchmakingService.acceptRequest(u2, requestId);

        assertEquals(PartnerRequestStatus.ACCEPTED, result.getStatus());
        assertEquals(PartnerRequestStatus.ACCEPTED, pending.getStatus());
        verify(requestRepository).cancelOtherPendingForPets(eq(requestId), eq(Set.of(p1, p2)));
        verify(notificationPublisher, times(2)).sendPartnerMatchNotification(
                any(), any(), any(), any(), anyString(), anyString());
        verify(feedCache).evictAll();
        verify(matchRepository).saveAndFlush(any(PetMatch.class));
        var lockOrder = inOrder(requestRepository, petRepository);
        lockOrder.verify(requestRepository).findPetIdsById(requestId);
        lockOrder.verify(petRepository).findAllByIdForUpdate(argThat(ids ->
                ids.equals(List.of(p1, p2))));
        lockOrder.verify(requestRepository).findByIdForUpdate(requestId);
    }

    @Test
    void acceptRequest_alreadyMatched_conflict() {
        UUID requestId = UUID.randomUUID();
        PetPartnerRequest pending = PetPartnerRequest.builder()
                .id(requestId)
                .fromPetId(p1)
                .toPetId(p2)
                .fromOwnerId(u1)
                .toOwnerId(u2)
                .status(PartnerRequestStatus.PENDING)
                .build();
        stubLockedRequest(requestId, pending);
        when(matchRepository.existsActiveByPet(p1)).thenReturn(true);

        assertThrows(PetAlreadyMatched.class, () -> matchmakingService.acceptRequest(u2, requestId));
        verify(matchRepository, never()).saveAndFlush(any());
    }

    @Test
    void acceptRequest_matchConstraintFailure_isReportedWithoutChangingRequest() {
        UUID requestId = UUID.randomUUID();
        PetPartnerRequest pending = PetPartnerRequest.builder()
                .id(requestId)
                .fromPetId(p1)
                .toPetId(p2)
                .fromOwnerId(u1)
                .toOwnerId(u2)
                .status(PartnerRequestStatus.PENDING)
                .build();
        stubLockedRequest(requestId, pending);
        when(matchRepository.existsActiveByPet(any())).thenReturn(false);
        when(matchRepository.saveAndFlush(any()))
                .thenThrow(new DataIntegrityViolationException("active match conflict"));

        assertThrows(PetAlreadyMatched.class, () -> matchmakingService.acceptRequest(u2, requestId));

        assertEquals(PartnerRequestStatus.PENDING, pending.getStatus());
        verify(requestRepository, never()).cancelOtherPendingForPets(any(), anyCollection());
        verify(notificationPublisher, never()).sendPartnerMatchNotification(
                any(), any(), any(), any(), anyString(), anyString());
    }

    @Test
    void endMatch_evictsAll() {
        UUID matchId = UUID.randomUUID();
        PetMatch match = PetMatch.builder().id(matchId).petAId(p1).petBId(p2).build();
        when(matchRepository.findById(matchId)).thenReturn(Optional.of(match));
        when(petRepository.findById(p1)).thenReturn(Optional.of(pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex")));
        when(petRepository.findById(p2)).thenReturn(Optional.of(pet(p2, u2, PetSpecies.DOG, Gender.FEMALE, "Bella")));
        when(matchRepository.save(match)).thenReturn(match);
        when(conversionService.mapToMatchDTO(any(), eq(p1), any()))
                .thenReturn(PetMatchDTO.builder().matchId(matchId).build());

        matchmakingService.endMatch(u1, matchId);

        verify(feedCache).evictAll();
        verify(notificationPublisher).sendPartnerEndedNotification(
                eq(u2), eq(u1), eq(matchId), eq(p1), eq("Rex"), eq("Bella"));
    }

    private void stubValidPair() {
        when(petRepository.findById(p1)).thenReturn(Optional.of(pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex")));
        when(petRepository.findById(p2)).thenReturn(Optional.of(pet(p2, u2, PetSpecies.DOG, Gender.FEMALE, "Bella")));
        when(matchRepository.existsActiveByPet(any())).thenReturn(false);
        when(requestRepository.existsByFromPetIdAndToPetIdAndStatus(any(), any(), any())).thenReturn(false);
    }

    private void stubLockedRequest(UUID requestId, PetPartnerRequest request) {
        Pet fromPet = pet(request.getFromPetId(), request.getFromOwnerId(), PetSpecies.DOG, Gender.MALE, "Rex");
        Pet toPet = pet(request.getToPetId(), request.getToOwnerId(), PetSpecies.DOG, Gender.FEMALE, "Bella");
        PetPartnerRequestRepository.RequestPetIds ids = mock(PetPartnerRequestRepository.RequestPetIds.class);
        when(ids.getFromPetId()).thenReturn(request.getFromPetId());
        when(ids.getToPetId()).thenReturn(request.getToPetId());
        when(requestRepository.findPetIdsById(requestId)).thenReturn(Optional.of(ids));
        when(petRepository.findAllByIdForUpdate(anyCollection())).thenReturn(List.of(fromPet, toPet));
        when(requestRepository.findByIdForUpdate(requestId)).thenReturn(Optional.of(request));
    }
}
