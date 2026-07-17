package com.example.fauna.service;

import com.example.fauna._user.user.UserNotFound;
import com.example.fauna._user._admin.dto.admin.AdminDTO;
import com.example.fauna._pet.pet.PetDTO;
import com.example.fauna._user.user.RegisterUserDTO;
import com.example.fauna._user.user.UserCoreCache;
import com.example.fauna._user.user.UserProfileDTO;
import com.example.fauna._notification.notification.NotificationDTO;
import com.example.fauna._notification.notification.Notification;
import com.example.fauna._user._admin.Admin;
import com.example.fauna._pet.Pet;
import com.example.fauna._user.User;
import com.example.fauna._notification.NotificationStatus;
import com.example.fauna._notification.NotificationType;
import com.example.fauna.service._impl.DTOConversionService;
import com.example.fauna._cloud.MediaService;
import com.example.fauna._user._admin.AdminRole;
import com.example.fauna._pet.Gender;
import com.example.fauna._pet.PetSpecies;
import com.example.fauna._message.MessageReactionRepository;
import com.example.fauna._pet.PetRepository;
import com.example.fauna._user.UserRepository;
import com.example.fauna._user.IPresenceService;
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
    private MessageReactionRepository messageReactionRepository;
    private IPresenceService presenceService;
    private MediaService mediaService;
    private DTOConversionService conversionService;
    private DTOConversionService dtoConversionService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        petRepository = mock(PetRepository.class);
        messageReactionRepository = mock(MessageReactionRepository.class);
        presenceService = mock(IPresenceService.class);
        mediaService = mock(MediaService.class);
        conversionService = new DTOConversionService(userRepository, petRepository, messageReactionRepository, presenceService, mediaService);
        dtoConversionService = conversionService;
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
        pet.setUserId(userId);
        List<Pet> pets = new ArrayList<>();
        pets.add(pet);

        User user = new User();
        user.setUserId(userId);
        user.setUsername("jane");
        user.setEmail("JANE@EXAMPLE.COM");
        user.setName("Jane Doe");
        user.setBio("About me");
        UUID profileMediaId = UUID.randomUUID();
        user.setProfilePictureMediaId(profileMediaId);
        user.setBlocked(false);
        when(mediaService.resolveUrls(List.of(profileMediaId))).thenReturn(List.of("http://pic"));
        when(petRepository.findByUserId(userId)).thenReturn(pets);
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
        UUID profileMediaId = UUID.randomUUID();
        UserCoreCache core = new UserCoreCache(
                userId, "jane", "jane@example.com", "Jane Doe",
                "About me", profileMediaId, false
        );
        when(mediaService.resolveUrls(List.of(profileMediaId))).thenReturn(List.of("http://pic"));
        User owner = new User();
        owner.setUserId(userId);
        Pet pet = new Pet();
        pet.setPetId(UUID.randomUUID());
        pet.setName("Fluffy");
        pet.setDateOfBirth(LocalDate.now().minusYears(2));
        pet.setUserId(userId);
        when(petRepository.findByUserId(userId)).thenReturn(List.of(pet));
        when(presenceService.isOnline(userId)).thenReturn(true);

        UserProfileDTO dto = conversionService.mapToUserProfileDto(core);

        assertEquals(userId, dto.getUserId());
        assertEquals("jane", dto.getUsername());
        assertEquals(1, dto.getMyPets().size());
        assertTrue(dto.isOnline());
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
        UUID vaccineId = UUID.randomUUID();
        UUID pictureId = UUID.randomUUID();
        pet.setMyVaccinesMediaIds(Collections.singletonList(vaccineId));
        pet.setMyPicturesMediaIds(Collections.singletonList(pictureId));
        pet.setUserId(userId);
        when(mediaService.resolveUrls(Collections.singletonList(vaccineId))).thenReturn(Collections.singletonList("img1"));
        when(mediaService.resolveUrls(Collections.singletonList(pictureId))).thenReturn(Collections.singletonList("img2"));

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
        assertEquals(userId, pet.getUserId());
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
    void shouldConvertNotificationToNotificationDTOWithAllFields() {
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