package com.example.fauna.partner.service.impl;

import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna.chat.model.dto.ChatDTO;
import com.example.fauna.chat.service.contract.IChatService;
import com.example.fauna.notification.service.impl.NotificationPublisher;
import com.example.fauna.partner.model.dto.SwipeRequestDTO;
import com.example.fauna.partner.model.dto.SwipeResultDTO;
import com.example.fauna.partner.model.entity.PetMatch;
import com.example.fauna.partner.model.exception.SwipeNotAllowed;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.partner.repository.PetPartnerProfileRepository;
import com.example.fauna.partner.repository.PetSwipeRepository;
import com.example.fauna.partner.service.contract.IMatchmakingConversionService;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.social.model.exception.SocialBlockingExist;
import com.example.fauna.social.repository.BlockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MatchmakingServiceTest {

    @Mock private PetRepository petRepository;
    @Mock private com.example.fauna.user.repository.UserRepository userRepository;
    @Mock private PetPartnerProfileRepository partnerProfileRepository;
    @Mock private PetSwipeRepository swipeRepository;
    @Mock private PetMatchRepository matchRepository;
    @Mock private BlockRepository blockRepository;
    @Mock private IChatService chatService;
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

    private SwipeRequestDTO swipeReq(UUID from, UUID to, boolean liked) {
        return new SwipeRequestDTO(from, to, liked);
    }

    @Test
    void swipe_selfPet_rejected() {
        assertThrows(SwipeNotAllowed.class,
                () -> matchmakingService.swipe(u1, swipeReq(p1, p1, true)));
    }

    @Test
    void swipe_notOwnedFromPet_rejected() {
        when(petRepository.findById(p1)).thenReturn(Optional.of(pet(p1, u2, PetSpecies.DOG, Gender.MALE, "Rex")));
        assertThrows(UserAccessDenied.class,
                () -> matchmakingService.swipe(u1, swipeReq(p1, p2, true)));
    }

    @Test
    void swipe_onOwnOtherPet_rejected() {
        when(petRepository.findById(p1)).thenReturn(Optional.of(pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex")));
        when(petRepository.findById(p2)).thenReturn(Optional.of(pet(p2, u1, PetSpecies.DOG, Gender.FEMALE, "Bella")));
        assertThrows(SwipeNotAllowed.class,
                () -> matchmakingService.swipe(u1, swipeReq(p1, p2, true)));
    }

    @Test
    void swipe_targetNotAvailable_rejected() {
        when(petRepository.findById(p1)).thenReturn(Optional.of(pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex")));
        when(petRepository.findById(p2)).thenReturn(Optional.of(pet(p2, u2, PetSpecies.DOG, Gender.FEMALE, "Bella")));
        when(partnerProfileRepository.existsByPetIdAndActiveTrue(p2)).thenReturn(false);
        assertThrows(SwipeNotAllowed.class,
                () -> matchmakingService.swipe(u1, swipeReq(p1, p2, true)));
    }

    @Test
    void swipe_speciesMismatch_rejected() {
        when(petRepository.findById(p1)).thenReturn(Optional.of(pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex")));
        when(petRepository.findById(p2)).thenReturn(Optional.of(pet(p2, u2, PetSpecies.CAT, Gender.FEMALE, "Bella")));
        when(partnerProfileRepository.existsByPetIdAndActiveTrue(p2)).thenReturn(true);
        assertThrows(SwipeNotAllowed.class,
                () -> matchmakingService.swipe(u1, swipeReq(p1, p2, true)));
    }

    @Test
    void swipe_sameGender_rejected() {
        when(petRepository.findById(p1)).thenReturn(Optional.of(pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex")));
        when(petRepository.findById(p2)).thenReturn(Optional.of(pet(p2, u2, PetSpecies.DOG, Gender.MALE, "Max")));
        when(partnerProfileRepository.existsByPetIdAndActiveTrue(p2)).thenReturn(true);
        assertThrows(SwipeNotAllowed.class,
                () -> matchmakingService.swipe(u1, swipeReq(p1, p2, true)));
    }

    @Test
    void swipe_blocked_rejected() {
        when(petRepository.findById(p1)).thenReturn(Optional.of(pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex")));
        when(petRepository.findById(p2)).thenReturn(Optional.of(pet(p2, u2, PetSpecies.DOG, Gender.FEMALE, "Bella")));
        when(partnerProfileRepository.existsByPetIdAndActiveTrue(p2)).thenReturn(true);
        when(blockRepository.existsByBlockerIdAndBlockedId(u2, u1)).thenReturn(true);
        assertThrows(SocialBlockingExist.class,
                () -> matchmakingService.swipe(u1, swipeReq(p1, p2, true)));
    }

    @Test
    void swipe_likeWithoutReciprocal_noMatch() {
        stubValidPair();
        when(swipeRepository.existsByFromPetIdAndToPetIdAndLikedTrue(p2, p1)).thenReturn(false);

        SwipeResultDTO result = matchmakingService.swipe(u1, swipeReq(p1, p2, true));

        assertFalse(result.isMatched());
        verify(swipeRepository).save(any());
        verify(chatService, never()).createChatIfNotExists(any(), any());
        verify(matchRepository, never()).save(any());
    }

    @Test
    void swipe_pass_savedNoReciprocalCheck() {
        stubValidPair();

        SwipeResultDTO result = matchmakingService.swipe(u1, swipeReq(p1, p2, false));

        assertFalse(result.isMatched());
        verify(swipeRepository).save(any());
        verify(swipeRepository, never()).existsByFromPetIdAndToPetIdAndLikedTrue(any(), any());
        verify(chatService, never()).createChatIfNotExists(any(), any());
    }

    @Test
    void swipe_mutualLike_createsMatchAndChat() {
        stubValidPair();
        when(swipeRepository.existsByFromPetIdAndToPetIdAndLikedTrue(p2, p1)).thenReturn(true);
        when(matchRepository.findByPetAIdAndPetBId(any(), any())).thenReturn(Optional.empty());
        UUID matchId = UUID.randomUUID();
        when(matchRepository.save(any())).thenAnswer(inv -> {
            PetMatch m = inv.getArgument(0);
            m.setId(matchId);
            return m;
        });
        UUID chatId = UUID.randomUUID();
        when(chatService.createChatIfNotExists(u1, u2))
                .thenReturn(ChatDTO.builder().chatId(chatId).build());

        SwipeResultDTO result = matchmakingService.swipe(u1, swipeReq(p1, p2, true));

        assertTrue(result.isMatched());
        verify(chatService).createChatIfNotExists(u1, u2);
        verify(notificationPublisher, times(2)).sendPartnerMatchNotification(any(), any(), any(), anyString());
    }

    private void stubValidPair() {
        when(petRepository.findById(p1)).thenReturn(Optional.of(pet(p1, u1, PetSpecies.DOG, Gender.MALE, "Rex")));
        when(petRepository.findById(p2)).thenReturn(Optional.of(pet(p2, u2, PetSpecies.DOG, Gender.FEMALE, "Bella")));
        when(partnerProfileRepository.existsByPetIdAndActiveTrue(p2)).thenReturn(true);
        when(swipeRepository.findByFromPetIdAndToPetId(p1, p2)).thenReturn(Optional.empty());
    }
}
