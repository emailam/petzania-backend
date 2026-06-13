package com.example.fauna.service;

import com.example.fauna.exception.petpost.PetPostInterestNotFound;
import com.example.fauna.exception.petpost.PetPostNotFound;
import com.example.fauna.exception.user.BlockingExist;
import com.example.fauna.exception.user.UserAccessDenied;
import com.example.fauna.exception.user.UserNotFound;
import com.example.fauna.model.dto.pet.PetDTO;
import com.example.fauna.model.dto.pet.UpdatePetDTO;
import com.example.fauna.model.dto.petpost.CreatePetPostDTO;
import com.example.fauna.model.dto.petpost.PetPostFilterDTO;
import com.example.fauna.model.dto.petpost.PetPostDTO;
import com.example.fauna.model.dto.petpost.UpdatePetPostDTO;
import com.example.fauna.model.entity.adoption_and_breeding.PetPost;
import com.example.fauna.model.entity.adoption_and_breeding.PetPostInterest;
import com.example.fauna.model.entity.adoption_and_breeding.PetPostInterestId;
import com.example.fauna.model.entity.user_management.Pet;
import com.example.fauna.model.entity.user_management.User;
import com.example.fauna.model.enumeration.*;
import com.example.fauna.repository.adoption_and_breeding.PetPostInterestRepository;
import com.example.fauna.repository.adoption_and_breeding.PetPostRepository;
import com.example.fauna.repository.friends_and_chats.BlockRepository;
import com.example.fauna.repository.user_management.UserRepository;
import com.example.fauna.service._impl.adoption_and_breeding.PetPostService;
import com.example.fauna.service._impl.notification.NotificationPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.stubbing.OngoingStubbing;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(org.mockito.junit.jupiter.MockitoExtension.class)
class PetPostServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PetPostRepository petPostRepository;
    @Mock
    private BlockRepository blockRepository;
    @Mock
    private IDTOConversionService dtoConversionService;
    @Mock
    private PetPostInterestRepository petPostInterestRepository;
    @Mock
    private NotificationPublisher notificationPublisher;

    @InjectMocks
    private PetPostService petPostService;

    @BeforeEach
    void setUp() {
        // MockitoExtension takes care of init
    }

    // -------------------------
    // createPetPost tests
    // -------------------------
    @Test
    void createPetPost_success_savesAndReturnsDTO() {
        UUID ownerId = UUID.randomUUID();

        PetDTO petDTO = PetDTO.builder()
                .name("Buddy")
                .breed("Mix")
                .dateOfBirth(LocalDate.now().minusYears(1))
                .gender(Gender.MALE)
                .species(PetSpecies.DOG)
                .build();

        CreatePetPostDTO dto = CreatePetPostDTO.builder()
                .petDTO(petDTO)
                .description("Friendly dog")
                .latitude(30.0)
                .longitude(31.0)
                .postType(PetPostType.BREEDING)
                .build();

        User owner = User.builder().userId(ownerId).username("owner").verified(true).online(true).isBlocked(false).build();
        Pet pet = Pet.builder()
                .name("Buddy")
                .breed("Mix")
                .dateOfBirth(LocalDate.now().minusYears(1))
                .gender(Gender.MALE)
                .species(PetSpecies.DOG)
                .build();

        PetPost saved = PetPost.builder()
                .postId(UUID.randomUUID())
                .owner(owner)
                .pet(pet)
                .description(dto.getDescription())
                .postType(dto.getPostType())
                .latitude(dto.getLatitude())
                .longitude(dto.getLongitude())
                .createdAt(Instant.now())
                .build();

        when(userRepository.findById(ownerId)).thenReturn(Optional.of(owner));
        when(dtoConversionService.mapToPet(dto.getPetDTO())).thenReturn(pet);
        when(petPostRepository.save(any(PetPost.class))).thenReturn(saved);
        when(dtoConversionService.mapToPetPostDTO(saved)).thenReturn(new PetPostDTO());

        PetPostDTO result = petPostService.createPetPost(dto, ownerId);

        assertNotNull(result);
        verify(petPostRepository, times(1)).save(argThat(pp ->
                pp.getOwner() == owner &&
                        pp.getPet() == pet &&
                        dto.getDescription().equals(pp.getDescription()) &&
                        dto.getPostType() == pp.getPostType()
        ));
    }

    @Test
    void createPetPost_userNotFound_throwsUserNotFound() {
        UUID ownerId = UUID.randomUUID();
        CreatePetPostDTO dto = CreatePetPostDTO.builder()
                .petDTO(PetDTO.builder()
                        .name("x")
                        .breed("y")
                        .dateOfBirth(LocalDate.now().minusYears(1))
                        .gender(Gender.MALE)
                        .species(PetSpecies.DOG)
                        .build())
                .postType(PetPostType.BREEDING)
                .latitude(0.0)
                .longitude(0.0)
                .build();

        when(userRepository.findById(ownerId)).thenReturn(Optional.empty());
        assertThrows(UserNotFound.class, () -> petPostService.createPetPost(dto, ownerId));
    }

    // -------------------------
    // getPetPostById tests
    // -------------------------
    @Test
    void getPetPostById_success_returnsDTO() {
        UUID postId = UUID.randomUUID();
        PetPost post = PetPost.builder()
                .postId(postId)
                .owner(User.builder().userId(UUID.randomUUID()).verified(true).online(true).isBlocked(false).build())
                .pet(Pet.builder().name("x").build())
                .createdAt(Instant.now())
.build();

        when(petPostRepository.findById(postId)).thenReturn(Optional.of(post));
        Instant now = Instant.now();
        PetDTO petDTO = PetDTO.builder()
                .name("x")
                .breed("mix")
                .dateOfBirth(LocalDate.now().minusYears(1))
                .gender(Gender.MALE)
                .species(PetSpecies.DOG)
                .build();
        PetPostDTO dto = PetPostDTO.builder()
                .postId(postId)
                .ownerId(post.getOwner().getUserId())
                .petDTO(petDTO)
                .postStatus(PetPostStatus.PENDING)
                .reactedUsersIds(Collections.emptySet())
                .reacts(0)
                .latitude(0.0)
                .longitude(0.0)
                .postType(PetPostType.BREEDING)
                .createdAt(now)
                .updatedAt(now)
                .build();
        when(dtoConversionService.mapToPetPostDTO(post)).thenReturn(dto);

        PetPostDTO result = petPostService.getPetPostById(postId);
        assertNotNull(result);
        assertEquals(postId, result.getPostId());
        verify(petPostRepository, times(1)).findById(postId);
    }

    @Test
    void getPetPostById_notFound_throwsPetPostNotFound() {
        UUID postId = UUID.randomUUID();
        when(petPostRepository.findById(postId)).thenReturn(Optional.empty());
        assertThrows(PetPostNotFound.class, () -> petPostService.getPetPostById(postId));
    }

    // -------------------------
    // updatePetPost tests
    // -------------------------
    @Test
    void updatePetPost_success_updatesFieldsAndPet() {
        UUID postId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        User owner = User.builder().userId(ownerId).username("owner").verified(true).online(true).isBlocked(false).build();
        Pet pet = Pet.builder()
                .name("OldName")
                .breed("OldBreed")
                .dateOfBirth(LocalDate.now().minusYears(2))
                .gender(Gender.FEMALE)
                .species(PetSpecies.CAT)
                .build();

        PetPost post = PetPost.builder()
                .postId(postId)
                .owner(owner)
                .pet(pet)
                .description("old")
                .latitude(1.0)
                .longitude(1.0)
                .postStatus(PetPostStatus.PENDING)
                .createdAt(Instant.now())
.build();

        UpdatePetDTO updPet = UpdatePetDTO.builder()
                .name("NewName")
                .description("new pet desc")
                .breed("NewBreed")
                .gender(Gender.MALE)
                .species(PetSpecies.DOG)
                .myVaccinesURLs(List.of("https://v1"))
                .myPicturesURLs(List.of("https://p1"))
                .build();

        UpdatePetPostDTO dto = UpdatePetPostDTO.builder()
                .description("new desc")
                .latitude(10.0)
                .longitude(11.0)
                .postStatus(PetPostStatus.COMPLETED)
                .updatePetDTO(updPet)
                .build();

        when(petPostRepository.findById(postId)).thenReturn(Optional.of(post));
        when(dtoConversionService.mapToPetPostDTO(post)).thenReturn(new PetPostDTO());

        PetPostDTO result = petPostService.updatePetPost(postId, dto, ownerId);

        assertNotNull(result);
        assertEquals("new desc", post.getDescription());
        assertEquals(10.0, post.getLatitude());
        assertEquals(11.0, post.getLongitude());
        assertEquals(PetPostStatus.COMPLETED, post.getPostStatus());
        assertEquals("NewName", post.getPet().getName());
        assertEquals("NewBreed", post.getPet().getBreed());
        assertEquals("new pet desc", post.getPet().getDescription());
        assertEquals(Gender.MALE, post.getPet().getGender());
        assertEquals(PetSpecies.DOG, post.getPet().getSpecies());
        assertEquals(List.of("https://v1"), post.getPet().getMyVaccinesURLs());
        assertEquals(List.of("https://p1"), post.getPet().getMyPicturesURLs());
        assertNotNull(post.getUpdatedAt());
        verify(petPostRepository, times(1)).findById(postId);
    }

    @Test
    void updatePetPost_onlyPartialUpdate_keepsOtherFields() {
        UUID postId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        User owner = User.builder().userId(ownerId).username("owner").verified(true).online(true).isBlocked(false).build();
        PetPost post = PetPost.builder()
                .postId(postId)
                .owner(owner)
                .description("old")
                .latitude(1.0)
                .longitude(1.0)
                .createdAt(Instant.now())
                .build();

        UpdatePetPostDTO dto = UpdatePetPostDTO.builder()
                .description("only description changed")
                .build();

        when(petPostRepository.findById(postId)).thenReturn(Optional.of(post));
        when(dtoConversionService.mapToPetPostDTO(post)).thenReturn(new PetPostDTO());

        petPostService.updatePetPost(postId, dto, ownerId);

        assertEquals("only description changed", post.getDescription());
        assertEquals(1.0, post.getLatitude()); // unchanged
    }

    @Test
    void updatePetPost_postNotFound_throwsPetPostNotFound() {
        UUID postId = UUID.randomUUID();
        when(petPostRepository.findById(postId)).thenReturn(Optional.empty());
        assertThrows(PetPostNotFound.class, () -> petPostService.updatePetPost(postId, new UpdatePetPostDTO(), UUID.randomUUID()));
    }

    @Test
    void updatePetPost_userNotOwner_throwsUserAccessDenied() {
        UUID postId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID otherUser = UUID.randomUUID();

        User owner = User.builder()
                .userId(ownerId)
                .verified(true)
                .online(true)
                .isBlocked(false)
                .build();

        PetPost post = PetPost.builder()
                .postId(postId)
                .owner(owner)
                .build();

        when(petPostRepository.findById(postId)).thenReturn(Optional.of(post));
        assertThrows(UserAccessDenied.class, () -> petPostService.updatePetPost(postId, new UpdatePetPostDTO(), otherUser));
    }

    // -------------------------
    // deletePetPostById tests
    // -------------------------
    @Test
    void deletePetPostById_success_deletesAndNotifies() {
        UUID postId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        User owner = User.builder()
                .userId(ownerId)
                .username("owner")
                .verified(true)
                .online(true)
                .isBlocked(false)
                .build();

        PetPost post = PetPost
                .builder()
                .postId(postId)
                .owner(owner)
                .build();

        when(petPostRepository.findById(postId)).thenReturn(Optional.of(post));
        doNothing().when(petPostRepository).deleteById(postId);
        doNothing().when(notificationPublisher).sendPetPostDeleted(postId);

        petPostService.deletePetPostById(postId, ownerId);

        verify(petPostRepository, times(1)).deleteById(postId);
        verify(notificationPublisher, times(1)).sendPetPostDeleted(postId);
    }

    @Test
    void deletePetPostById_postNotFound_throwsPetPostNotFound() {
        UUID postId = UUID.randomUUID();
        when(petPostRepository.findById(postId)).thenReturn(Optional.empty());
        assertThrows(PetPostNotFound.class, () -> petPostService.deletePetPostById(postId, UUID.randomUUID()));
    }

    @Test
    void deletePetPostById_userNotOwner_throwsUserAccessDenied() {
        UUID postId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID otherUser = UUID.randomUUID();

        User owner = User.builder()
                .userId(ownerId)
                .verified(true)
                .online(true)
                .isBlocked(false)
                .build();
        PetPost post = PetPost
                .builder()
                .postId(postId)
                .owner(owner)
                .build();

        when(petPostRepository.findById(postId)).thenReturn(Optional.of(post));
        assertThrows(UserAccessDenied.class, () -> petPostService.deletePetPostById(postId, otherUser));
    }

    // -------------------------
    // toggleReact tests
    // -------------------------
    @Test
    void toggleReact_postNotFound_throwsPetPostNotFound() {
        UUID postId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(petPostRepository.findById(postId)).thenReturn(Optional.empty());
        assertThrows(PetPostNotFound.class, () -> petPostService.toggleReact(postId, userId));
    }

    @Test
    void toggleReact_userNotFound_throwsUserNotFound() {
        UUID postId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        PetPost post = PetPost.builder()
                .postId(postId)
                .owner(User.builder()
                        .userId(UUID.randomUUID())
                        .verified(true)
                        .online(true)
                        .isBlocked(false)
                        .build())
                .build();
        when(petPostRepository.findById(postId)).thenReturn(Optional.of(post));
        when(userRepository.findById(userId)).thenReturn(Optional.empty());
        assertThrows(UserNotFound.class, () -> petPostService.toggleReact(postId, userId));
    }

    @Test
    void toggleReact_blockedByOwner_throwsBlockingExist() {
        UUID postId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        User user = User.builder()
                .userId(userId)
                .username("u1")
                .verified(true)
                .online(true)
                .isBlocked(false)
                .build();
        User owner = User.builder()
                .userId(ownerId)
                .username("owner")
                .verified(true)
                .online(true)
                .isBlocked(false)
                .build();
        PetPost post = PetPost
                .builder()
                .postId(postId)
                .owner(owner)
                .build();

        when(petPostRepository.findById(postId)).thenReturn(Optional.of(post));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(blockRepository.existsByBlocker_UserIdAndBlocked_UserId(ownerId, userId)).thenReturn(true);

        assertThrows(BlockingExist.class, () -> petPostService.toggleReact(postId, userId));
    }

    @Test
    void toggleReact_blockedByUser_throwsBlockingExist() {
        UUID postId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        User user = User.builder()
                .userId(userId)
                .username("u1")
                .verified(true)
                .online(true)
                .isBlocked(false)
                .build();
        User owner = User.builder()
                .userId(ownerId)
                .username("owner")
                .verified(true)
                .online(true)
                .isBlocked(false)
                .build();
        PetPost post = PetPost.builder()
                .postId(postId)
                .owner(owner)
                .build();

        when(petPostRepository.findById(postId)).thenReturn(Optional.of(post));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(blockRepository.existsByBlocker_UserIdAndBlocked_UserId(ownerId, userId)).thenReturn(false);
        when(blockRepository.existsByBlocker_UserIdAndBlocked_UserId(userId, ownerId)).thenReturn(true);

        assertThrows(BlockingExist.class, () -> petPostService.toggleReact(postId, userId));
    }

    @Test
    void toggleReact_likeThenUnlike_changesReactCountAndSendsNotificationOnlyOnLike() {
        UUID postId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        User user = User.builder()
                .userId(userId)
                .username("u1")
                .verified(true)
                .online(true)
                .isBlocked(false)
                .build();
        User owner = User
                .builder()
                .userId(ownerId)
                .username("owner")
                .verified(true)
                .online(true)
                .isBlocked(false)
                .build();
        PetPost post = PetPost.builder()
                .postId(postId)
                .owner(owner)
                .reacts(0)
                .reactedUsers(new HashSet<>())
                .build();

        when(petPostRepository.findById(postId)).thenReturn(Optional.of(post));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(blockRepository.existsByBlocker_UserIdAndBlocked_UserId(any(), any())).thenReturn(false);
        when(dtoConversionService.mapToPetPostDTO(post)).thenReturn(new PetPostDTO());
        doNothing().when(notificationPublisher).sendPetPostLikedNotification(any(), any(), any(), anyString());

        // Like
        petPostService.toggleReact(postId, userId);
        assertEquals(1, post.getReacts());
        assertTrue(post.getReactedUsers().contains(user));
        verify(notificationPublisher, times(1)).sendPetPostLikedNotification(ownerId, userId, postId, user.getUsername());

        // Unlike
        petPostService.toggleReact(postId, userId);
        assertEquals(0, post.getReacts());
        assertFalse(post.getReactedUsers().contains(user));

        // still only one notification
        verify(notificationPublisher, times(1)).sendPetPostLikedNotification(ownerId, userId, postId, user.getUsername());
    }

    // -------------------------
    // getFilteredPosts tests (fallback DB paging)
    // -------------------------
    @Test
    void getFilteredPosts_dbFallback_userNotFound_throwsUserNotFound() {
        UUID userId = UUID.randomUUID();
        PetPostFilterDTO filter = new PetPostFilterDTO();
        when(userRepository.existsById(userId)).thenReturn(false);
        assertThrows(UserNotFound.class, () -> petPostService.getFilteredPosts(userId, filter, 0, 10));
    }

    @Test
    void getFilteredPosts_dbFallback_success_returnsPage_sortedByField() {
        UUID userId = UUID.randomUUID();
        User user = User.builder()
                .userId(userId)
                .verified(true)
                .online(true)
                .isBlocked(false)
                .build();
        PetPostFilterDTO filter = PetPostFilterDTO.builder().sortBy(PetPostSortBy.REACTS).sortDesc(false).build();

        when(userRepository.existsById(userId)).thenReturn(true);
        when(blockRepository.findByBlockerUserId(userId)).thenReturn(Collections.emptyList());
        when(blockRepository.findByBlockedUserId(userId)).thenReturn(Collections.emptyList());

        PetPost p = PetPost.builder()
                .postId(UUID.randomUUID())
                .owner(user)
                .createdAt(Instant.now())
                .reacts(5)
                .build();
        Page<PetPost> page = new PageImpl<>(List.of(p), PageRequest.of(0, 1, Sort.by(Sort.Direction.ASC, "reacts")), 1);

        when(petPostRepository.findAll(anyPetPostSpecification(), any(Pageable.class))).thenReturn(page);
        when(dtoConversionService.mapToPetPostDTO(p)).thenReturn(new PetPostDTO());

        Page<PetPostDTO> result = petPostService.getFilteredPosts(userId, filter, 0, 1);
        assertEquals(1, result.getTotalElements());
        verify(petPostRepository, times(1)).findAll(anyPetPostSpecification(), any(Pageable.class));
    }

    @SuppressWarnings("unchecked")
    private Specification<PetPost> anyPetPostSpecification() {
        return any(Specification.class);
    }

    // -------------------------
    // markInterest tests
    // -------------------------
    @Test
    void markInterest_success_createsNewInterestAndSaves() {
        UUID userId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();

        User user = User.builder()
                .userId(userId)
                .verified(true)
                .online(true)
                .isBlocked(false)
                .build();
        PetPost post = PetPost.builder()
                .postId(postId)
                .build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(petPostRepository.findById(postId)).thenReturn(Optional.of(post));
        PetPostInterestId id = new PetPostInterestId(userId, postId);
        when(petPostInterestRepository.findById(id)).thenReturn(Optional.empty());

        petPostService.markInterest(postId, userId, InterestType.INTERESTED);

        // verify save called once with an interest that has the right id/user/post
        verify(petPostInterestRepository, times(1)).save(argThat(interest ->
                interest.getId().getUserId().equals(userId) &&
                        interest.getId().getPostId().equals(postId) &&
                        interest.getUser() == user &&
                        interest.getPost() == post && interest.getInterestType().equals(InterestType.INTERESTED)
        ));
    }

    @Test
    void markInterest_existingInterest_updatesType() {
        UUID userId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();

        User user = User.builder()
                .userId(userId)
                .verified(true)
                .online(true)
                .isBlocked(false)
                .build();
        PetPost post = PetPost.builder()
                .postId(postId)
                .build();
        PetPostInterestId id = new PetPostInterestId(userId, postId);
        PetPostInterest existing = PetPostInterest.builder().id(id).user(user).post(post).interestType(InterestType.NOT_INTERESTED).build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(petPostRepository.findById(postId)).thenReturn(Optional.of(post));
        when(petPostInterestRepository.findById(id)).thenReturn(Optional.of(existing));

        petPostService.markInterest(postId, userId, InterestType.INTERESTED);

        verify(petPostInterestRepository, times(1)).save(argThat(saved -> saved.getInterestType() == InterestType.INTERESTED));
    }

    @Test
    void markInterest_userNotFound_throwsUserNotFound() {
        UUID userId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        when(userRepository.findById(userId)).thenReturn(Optional.empty());
        assertThrows(UserNotFound.class, () -> petPostService.markInterest(postId, userId, InterestType.INTERESTED));
    }

    @Test
    void markInterest_postNotFound_throwsPetPostNotFound() {
        UUID userId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        when(userRepository.findById(userId)).thenReturn(Optional.of(User.builder()
                .userId(userId)
                .verified(true)
                .online(true)
                .isBlocked(false)
                .build()));
        when(petPostRepository.findById(postId)).thenReturn(Optional.empty());
        assertThrows(PetPostNotFound.class, () -> petPostService.markInterest(postId, userId, InterestType.INTERESTED));
    }

    // -------------------------
    // removeInterest tests
    // -------------------------
    @Test
    void removeInterest_success_deletesInterest() {
        UUID userId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        PetPostInterestId id = new PetPostInterestId(userId, postId);

        when(userRepository.existsById(userId)).thenReturn(true);
        when(petPostRepository.existsById(postId)).thenReturn(true);
        when(petPostInterestRepository.existsById(id)).thenReturn(true);

        petPostService.removeInterest(postId, userId);

        verify(petPostInterestRepository, times(1)).deleteById(id);
    }

    @Test
    void removeInterest_userNotFound_throwsUserNotFound() {
        UUID userId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();

        when(userRepository.existsById(userId)).thenReturn(false);
        assertThrows(UserNotFound.class, () -> petPostService.removeInterest(postId, userId));
    }

    @Test
    void removeInterest_postNotFound_throwsPetPostNotFound() {
        UUID userId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();

        when(userRepository.existsById(userId)).thenReturn(true);
        when(petPostRepository.existsById(postId)).thenReturn(false);

        assertThrows(PetPostNotFound.class, () -> petPostService.removeInterest(postId, userId));
    }

    @Test
    void removeInterest_interestNotFound_throwsPetPostInterestNotFound() {
        UUID userId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        PetPostInterestId id = new PetPostInterestId(userId, postId);

        when(userRepository.existsById(userId)).thenReturn(true);
        when(petPostRepository.existsById(postId)).thenReturn(true);
        when(petPostInterestRepository.existsById(id)).thenReturn(false);

        assertThrows(PetPostInterestNotFound.class, () -> petPostService.removeInterest(postId, userId));
    }

    // -------------------------
    // getAllPetPostsByUserId tests
    // -------------------------
    @Test
    void getAllPetPostsByUserId_userNotFound_throwsUserNotFound() {
        UUID requester = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        when(userRepository.existsById(userId)).thenReturn(false);
        assertThrows(UserNotFound.class, () -> petPostService.getAllPetPostsByUserId(requester, userId, 0, 10));
    }

    @Test
    void getAllPetPostsByUserId_blockingThrows() {
        UUID requester = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        when(userRepository.existsById(userId)).thenReturn(true);
        when(blockRepository.existsByBlocker_UserIdAndBlocked_UserId(requester, userId)).thenReturn(true);

        assertThrows(BlockingExist.class, () -> petPostService.getAllPetPostsByUserId(requester, userId, 0, 10));
    }

    @Test
    void getAllPetPostsByUserId_success_returnsPageMappedToDTO() {
        UUID requester = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        when(userRepository.existsById(userId)).thenReturn(true);
        when(blockRepository.existsByBlocker_UserIdAndBlocked_UserId(requester, userId)).thenReturn(false);
        block_repository_exists_reverse_false(requester, userId);

        PetPost p = PetPost.builder()
                .owner(User.builder()
                        .userId(userId)
                        .verified(true)
                        .online(true)
                        .isBlocked(false)
                        .build())
                .description("x")
                .createdAt(Instant.now())
                .build();

        Page<PetPost> page = new PageImpl<>(List.of(p), PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, "createdAt")), 1);
        when(petPostRepository.findAll(anyPetPostSpecification(), any(Pageable.class))).thenReturn(page);
        when(dtoConversionService.mapToPetPostDTO(p)).thenReturn(new PetPostDTO());

        Page<PetPostDTO> result = petPostService.getAllPetPostsByUserId(requester, userId, 0, 1);
        assertEquals(1, result.getTotalElements());
        verify(petPostRepository, times(1)).findAll(anyPetPostSpecification(), any(Pageable.class));
    }

    private OngoingStubbing<Boolean> block_repository_exists_reverse_false(UUID requester, UUID userId) {
        return when(blockRepository.existsByBlocker_UserIdAndBlocked_UserId(userId, requester)).thenReturn(false);
    }

    // End of tests
}

