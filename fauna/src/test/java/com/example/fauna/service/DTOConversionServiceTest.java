package com.example.fauna.service;

import com.example.fauna.exception.user.UserNotFound;
import com.example.fauna.model.dto.admin.AdminDTO;
import com.example.fauna.model.dto.media.MediaDTO;
import com.example.fauna.model.dto.media.MediaResponseDTO;
import com.example.fauna.model.dto.pet.PetDTO;
import com.example.fauna.model.dto.user.RegisterUserDTO;
import com.example.fauna.model.dto.user.UpdateUserProfileDto;
import com.example.fauna.model.dto.user.UserCoreCache;
import com.example.fauna.model.dto.user.UserProfileDTO;
import com.example.fauna.model.dto.notification.NotificationDTO;
import com.example.fauna.model.entity.notification.Notification;
import com.example.fauna.model.entity.user_management.Admin;
import com.example.fauna.model.entity.user_management.Media;
import com.example.fauna.model.entity.user_management.Pet;
import com.example.fauna.model.entity.user_management.User;
import com.example.fauna.model.enumeration.NotificationStatus;
import com.example.fauna.model.enumeration.NotificationType;
import com.example.fauna.service._impl.DTOConversionService;
import com.example.fauna.model.enumeration.AdminRole;
import com.example.fauna.model.enumeration.Gender;
import com.example.fauna.model.enumeration.PetSpecies;
import com.example.fauna.repository.user_management.PetRepository;
import com.example.fauna.repository.user_management.UserRepository;
import com.example.fauna.service.user_management.IPresenceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DTOConversionServiceTest {

    private UserRepository userRepository;
    private PetRepository petRepository;
    private IPresenceService presenceService;
    private DTOConversionService conversionService;
    private DTOConversionService dtoConversionService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        petRepository = mock(PetRepository.class);
        presenceService = mock(IPresenceService.class);
        conversionService = new DTOConversionService(userRepository, petRepository, presenceService);
        dtoConversionService = new DTOConversionService(userRepository, petRepository, presenceService);
    }

    @Test
    void mapToUserProfileDto_MapsCorrectly() {
        UUID userId = UUID.randomUUID();

        User author = new User();
        author.setUserId(userId);

        Pet pet = new Pet();
        pet.setPetId(UUID.randomUUID());
        pet.setName("Fluffy");
        pet.setDateOfBirth(LocalDate.now().minusYears(2));
        pet.setUser(author);
        List<Pet> pets = new ArrayList<>();
        pets.add(pet);

        User user = new User();
        user.setUserId(userId);
        user.setUsername("jane");
        user.setEmail("JANE@EXAMPLE.COM");
        user.setName("Jane Doe");
        user.setLoginTimes(10);
        user.setBio("About me");
        user.setProfilePictureURL("http://pic");
        user.setPhoneNumber("12345");
        user.setMyPets(pets);
        user.setBlocked(false);
        user.setOnline(true);
        when(presenceService.isOnline(userId)).thenReturn(true);

        UserProfileDTO dto = conversionService.mapToUserProfileDto(user);
        assertEquals(userId, dto.getUserId());
        assertEquals("jane", dto.getUsername());
        assertEquals("jane@example.com", dto.getEmail());
        assertEquals(1, dto.getMyPets().size());
        assertEquals("Fluffy", dto.getMyPets().get(0).getName());
        assertTrue(dto.isOnline());
    }

    @Test
    void mapToUserProfileDto_ReturnsNullIfUserIsNull() {
        assertNull(conversionService.mapToUserProfileDto((User) null));
    }

    @Test
    void mapToUserProfileDto_FromUserCoreCache_MapsCorrectly() {
        UUID userId = UUID.randomUUID();
        UserCoreCache core = new UserCoreCache(
                userId, "jane", "jane@example.com", "Jane Doe", 10,
                "About me", "http://pic", "12345", false
        );
        User owner = new User();
        owner.setUserId(userId);
        Pet pet = new Pet();
        pet.setPetId(UUID.randomUUID());
        pet.setName("Fluffy");
        pet.setDateOfBirth(LocalDate.now().minusYears(2));
        pet.setUser(owner);
        when(petRepository.findByUser_UserId(userId)).thenReturn(List.of(pet));
        when(presenceService.isOnline(userId)).thenReturn(true);

        UserProfileDTO dto = conversionService.mapToUserProfileDto(core);

        assertEquals(userId, dto.getUserId());
        assertEquals("jane", dto.getUsername());
        assertEquals(1, dto.getMyPets().size());
        assertTrue(dto.isOnline());
    }

    @Test
    void mapToUser_ConvertsUpdateUserProfileDto() {
        UpdateUserProfileDto dto = new UpdateUserProfileDto();
        dto.setName("Bob");
        dto.setBio("Bio");
        dto.setProfilePictureURL("url");
        dto.setPhoneNumber("555");

        User user = conversionService.mapToUser(dto);

        assertEquals("Bob", user.getName());
        assertEquals("Bio", user.getBio());
        assertEquals("url", user.getProfilePictureURL());
        assertEquals("555", user.getPhoneNumber());
    }

    @Test
    void mapToAdmin_ConvertsAdminDto() {
        AdminDTO dto = new AdminDTO(null, "adm", "pw", AdminRole.ADMIN);
        Admin admin = conversionService.mapToAdmin(dto);

        assertEquals("adm", admin.getUsername());
        assertEquals("pw", admin.getPassword());
        assertEquals(AdminRole.ADMIN, admin.getRole());
    }

    @Test
    void mapToAdminDTO_ReturnsNullIfAdminNull() {
        assertNull(conversionService.mapToAdminDTO(null));
    }

    @Test
    void mapToAdminDTO_MapsAllFields() {
        UUID adminId = UUID.randomUUID();
        Admin admin = new Admin();
        admin.setAdminId(adminId);
        admin.setUsername("a");
        admin.setPassword("pw");

        admin.setRole(AdminRole.ADMIN);

        AdminDTO dto = conversionService.mapToAdminDTO(admin);

        assertEquals(adminId, dto.getAdminId());
        assertEquals("a", dto.getUsername());
        assertEquals("pw", dto.getPassword());
        assertEquals(AdminRole.ADMIN, dto.getAdminRole());
    }

    @Test
    void mapToPetDto_ReturnsNullIfPetNull() {
        assertNull(conversionService.mapToPetDto(null));
    }

    @Test
    void mapToPetDto_MapsAllFields() {
        UUID petId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        User user = new User();
        user.setUserId(userId);

        Pet pet = new Pet();
        pet.setPetId(petId);
        pet.setName("Rex");
        pet.setDescription("desc");
        pet.setGender(Gender.MALE);
        pet.setDateOfBirth(LocalDate.now().minusYears(3));
        pet.setBreed("breed");
        pet.setSpecies(PetSpecies.CAT);
        pet.setMyVaccinesURLs(Collections.singletonList("img1"));
        pet.setMyPicturesURLs(Collections.singletonList("img2"));
        pet.setUser(user);

        PetDTO dto = conversionService.mapToPetDto(pet);
        assertEquals("Rex", dto.getName());
        assertNotNull(dto.getAge());
        assertEquals(userId, dto.getUserId());
    }

    @Test
    void mapToPet_ThrowsUserNotFound() {
        PetDTO dto = new PetDTO();
        dto.setUserId(UUID.randomUUID());
        when(userRepository.findById(any())).thenReturn(Optional.empty());

        assertThrows(UserNotFound.class, () -> conversionService.mapToPet(dto));
    }

    @Test
    void mapToPet_Success() {
        UUID userId = UUID.randomUUID();
        PetDTO dto = new PetDTO();
        dto.setName("Ruffus");
        dto.setUserId(userId);

        User user = new User();
        user.setUserId(userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        Pet pet = conversionService.mapToPet(dto);
        assertEquals("Ruffus", pet.getName());
        assertEquals(userId, pet.getUser().getUserId());
    }

    @Test
    void mapToUser_FromRegisterUserDTOWorks() {
        RegisterUserDTO reg = new RegisterUserDTO();
        reg.setUsername("asmith");
        reg.setEmail("AS@i.com");
        reg.setPassword("pass");
        User user = conversionService.mapToUser(reg);

        assertEquals("asmith", user.getUsername());
        assertEquals("as@i.com", user.getEmail());
        assertEquals("pass", user.getPassword());
    }

    @Test
    void mapToMedia_Works() {
        MediaDTO dto = new MediaDTO();
        dto.setKey("abc");
        dto.setFormat("jpg");
        dto.setType("pic");
        dto.setUploadedAt(null);

        Media media = conversionService.mapToMedia(dto);
        assertEquals("abc", media.getKey());
        assertEquals("jpg", media.getFormat());
        assertEquals("pic", media.getType());
    }

    @Test
    void mediaToDto_Works() {
        UUID mediaId = UUID.randomUUID();
        Media media = new Media();
        media.setMediaId(mediaId);
        media.setKey("z");
        media.setFormat("png");
        media.setType("note");
        media.setUploadedAt(null);

        MediaResponseDTO dto = conversionService.mediaToDto(media);
        assertEquals(mediaId, dto.getMediaId());
        assertEquals("z", dto.getKey());
        assertEquals("png", dto.getFormat());
        assertEquals("note", dto.getType());
    }

    @Test
    void getPetAge_ReturnsCorrectAge() {
        LocalDate dob = LocalDate.now().minusYears(2).minusMonths(3);
        String age = conversionService.getPetAge(dob);
        assertTrue(age.contains("2 years") && age.contains("3 months"));
    }

    @Test
    void getPetAge_LessThanOneYear() {
        LocalDate dob = LocalDate.now().minusMonths(4);
        String age = conversionService.getPetAge(dob);
        assertEquals("4 months", age);
    }

    @Test
    @DisplayName("Should convert notification to DTO with all fields")
    void shouldConvertNotificationToDTOWithAllFields() {
        // Arrange
        UUID notificationId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();
        UUID entityId = UUID.randomUUID();
        Instant createdAt = Instant.now();

        Notification notification = Notification.builder()
                .notificationId(notificationId)
                .recipientId(recipientId)
                .initiatorId(recipientId)
                .entityId(entityId)
                .type(NotificationType.NEW_FOLLOWER)
                .message("John Doe accepted your friend request")
                .status(NotificationStatus.UNREAD)
                .createdAt(createdAt)
                .build();

        // Act
        NotificationDTO dto = dtoConversionService.toDTO(notification);

        // Assert
        assertNotNull(dto);
        assertEquals(notificationId, dto.getNotificationId());
        assertEquals(recipientId, dto.getRecipientId());
        assertEquals(NotificationType.NEW_FOLLOWER, dto.getType());
        assertEquals("John Doe accepted your friend request", dto.getMessage());
        assertEquals(NotificationStatus.UNREAD, dto.getStatus());
        assertEquals(entityId,dto.getEntityId());
        assertEquals(createdAt, dto.getCreatedAt());
    }

    @Test
    @DisplayName("Should handle notification with null attributes")
    void shouldHandleNotificationWithNullAttributes() {
        // Arrange
        Notification notification = Notification.builder()
                .notificationId(UUID.randomUUID())
                .recipientId(UUID.randomUUID())
                .type(NotificationType.NEW_FOLLOWER)
                .message("You have a new follower")
                .status(NotificationStatus.READ)
                .createdAt(Instant.now())
                .build();

        // Act
        NotificationDTO dto = dtoConversionService.toDTO(notification);

        // Assert
        assertNotNull(dto);
        assertNull(dto.getEntityId());
    }

    @Test
    @DisplayName("Should handle notification with empty attributes")
    void shouldHandleNotificationWithEmptyAttributes() {
        // Arrange
        Notification notification = Notification.builder()
                .notificationId(UUID.randomUUID())
                .recipientId(UUID.randomUUID())
                .entityId(UUID.randomUUID())
                .type(NotificationType.PET_POST_LIKED)
                .message("Your pet post was liked")
                .status(NotificationStatus.UNREAD)
                .createdAt(Instant.now())
                .build();

        // Act
        NotificationDTO dto = dtoConversionService.toDTO(notification);


        // Assert
        assertNotNull(dto);
        assertNotNull(dto.getEntityId());
    }

    @Test
    @DisplayName("Should handle null notification")
    void shouldHandleNullNotification() {
        // Act & Assert
        assertThrows(NullPointerException.class, () ->
                dtoConversionService.toDTO(null));
    }

    @Test
    @DisplayName("Should preserve all notification types")
    void shouldPreserveAllNotificationTypes() {
        // Test each notification type
        for (NotificationType type : NotificationType.values()) {
            // Arrange
            Notification notification = Notification.builder()
                    .notificationId(UUID.randomUUID())
                    .recipientId(UUID.randomUUID())
                    .type(type)
                    .message("Test message for " + type)
                    .status(NotificationStatus.UNREAD)
                    .createdAt(Instant.now())
                    .build();

            // Act
            NotificationDTO dto = dtoConversionService.toDTO(notification);

            // Assert
            assertEquals(type, dto.getType());
        }
    }

    @Test
    @DisplayName("Should preserve all notification statuses")
    void shouldPreserveAllNotificationStatuses() {
        // Test each notification status
        for (NotificationStatus status : NotificationStatus.values()) {
            // Arrange
            Notification notification = Notification.builder()
                    .notificationId(UUID.randomUUID())
                    .recipientId(UUID.randomUUID())
                    .type(NotificationType.NEW_FOLLOWER)
                    .message("Test message")
                    .status(status)
                    .createdAt(Instant.now())
                    .build();

            // Act
            NotificationDTO dto = dtoConversionService.toDTO(notification);

            // Assert
            assertEquals(status, dto.getStatus());
        }
    }
}