package com.example.fauna.partner.service.impl;

import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna.notification.service.impl.NotificationPublisher;
import com.example.fauna.partner.model.dto.CreatePartnerRequestDTO;
import com.example.fauna.partner.model.dto.PartnerRequestDTO;
import com.example.fauna.partner.model.entity.PetMatch;
import com.example.fauna.partner.model.entity.PetPartnerRequest;
import com.example.fauna.partner.model.enums.PartnerRequestStatus;
import com.example.fauna.partner.model.exception.PartnerRequestNotAllowed;
import com.example.fauna.partner.model.exception.PetAlreadyMatched;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.partner.repository.PetPartnerProfileRepository;
import com.example.fauna.partner.repository.PetPartnerRequestRepository;
import com.example.fauna.partner.service.contract.IMatchmakingConversionService;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.social.model.exception.SocialBlockingExist;
import com.example.fauna.social.util.BlockGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MatchmakingServiceTest {

    @Mock private PetRepository petRepository;
    @Mock private com.example.fauna.user.repository.UserRepository userRepository;
    @Mock private PetPartnerProfileRepository partnerProfileRepository;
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
        return Pet.builder().petId(petId).userId(ownerId).species(species).gender(gender).name(name).build();
    }

    private CreatePartnerRequestDTO req(UUID from, UUID to) {
        return new CreatePartnerRequestDTO(from, to);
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
    void createRequest_inactiveProfile_rejected() {
        when(petRepository.findById(p1)).thenReturn(Optional.of(pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex")));
        when(petRepository.findById(p2)).thenReturn(Optional.of(pet(p2, u2, PetSpecies.DOG, Gender.FEMALE, "Bella")));
        when(partnerProfileRepository.existsByPetIdAndActiveTrue(p1)).thenReturn(true);
        when(partnerProfileRepository.existsByPetIdAndActiveTrue(p2)).thenReturn(false);
        assertThrows(PartnerRequestNotAllowed.class,
                () -> matchmakingService.createRequest(u1, req(p1, p2)));
    }

    @Test
    void createRequest_speciesMismatch_rejected() {
        when(petRepository.findById(p1)).thenReturn(Optional.of(pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex")));
        when(petRepository.findById(p2)).thenReturn(Optional.of(pet(p2, u2, PetSpecies.CAT, Gender.FEMALE, "Bella")));
        when(partnerProfileRepository.existsByPetIdAndActiveTrue(any())).thenReturn(true);
        assertThrows(PartnerRequestNotAllowed.class,
                () -> matchmakingService.createRequest(u1, req(p1, p2)));
    }

    @Test
    void createRequest_sameGender_rejected() {
        when(petRepository.findById(p1)).thenReturn(Optional.of(pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex")));
        when(petRepository.findById(p2)).thenReturn(Optional.of(pet(p2, u2, PetSpecies.DOG, Gender.MALE, "Max")));
        when(partnerProfileRepository.existsByPetIdAndActiveTrue(any())).thenReturn(true);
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
        verify(notificationPublisher).sendPartnerRequestNotification(eq(u2), eq(u1), eq(p1), eq("Rex"));
        verify(feedCache).evict(p1);
        verify(feedCache).evict(p2);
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
        when(requestRepository.findByIdForUpdate(requestId)).thenReturn(Optional.of(pending));
        when(matchRepository.existsActiveByPet(p1)).thenReturn(false);
        when(matchRepository.existsActiveByPet(p2)).thenReturn(false);
        when(petRepository.findById(p1)).thenReturn(Optional.of(pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex")));
        when(petRepository.findById(p2)).thenReturn(Optional.of(pet(p2, u2, PetSpecies.DOG, Gender.FEMALE, "Bella")));
        when(matchRepository.save(any())).thenAnswer(inv -> {
            PetMatch m = inv.getArgument(0);
            m.setId(UUID.randomUUID());
            return m;
        });
        when(conversionService.mapToRequestDTO(any(), any(), any()))
                .thenReturn(PartnerRequestDTO.builder().requestId(requestId).status(PartnerRequestStatus.ACCEPTED).build());

        PartnerRequestDTO result = matchmakingService.acceptRequest(u2, requestId);

        assertEquals(PartnerRequestStatus.ACCEPTED, result.getStatus());
        verify(requestRepository).cancelOtherPendingForPets(eq(requestId), eq(Set.of(p1, p2)));
        verify(notificationPublisher, times(2)).sendPartnerMatchNotification(any(), any(), any(), anyString());
        verify(feedCache).evict(p1);
        verify(feedCache).evict(p2);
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
        when(requestRepository.findByIdForUpdate(requestId)).thenReturn(Optional.of(pending));
        when(matchRepository.existsActiveByPet(p1)).thenReturn(true);

        assertThrows(PetAlreadyMatched.class, () -> matchmakingService.acceptRequest(u2, requestId));
        verify(matchRepository, never()).save(any());
    }

    private void stubValidPair() {
        when(petRepository.findById(p1)).thenReturn(Optional.of(pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex")));
        when(petRepository.findById(p2)).thenReturn(Optional.of(pet(p2, u2, PetSpecies.DOG, Gender.FEMALE, "Bella")));
        when(partnerProfileRepository.existsByPetIdAndActiveTrue(any())).thenReturn(true);
        when(matchRepository.existsActiveByPet(any())).thenReturn(false);
        when(requestRepository.existsByFromPetIdAndToPetIdAndStatus(any(), any(), any())).thenReturn(false);
    }
}
