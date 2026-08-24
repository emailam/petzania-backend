package com.example.fauna.demo;

import com.example.fauna.app.repository.AppConfigRepository;
import com.example.fauna.app.service.contract.IAppConfigService;
import com.example.fauna.cloud.model.dto.MediaUploadResponseDTO;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.cloud.service.contract.ICloudService;
import com.example.fauna.pet.model.dto.UpdatePetDTO;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.service.contract.IPetService;
import com.example.fauna.user.model.dto.user.UpdateUserProfileDTO;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.repository.UserRepository;
import com.example.fauna.user.service.contract.IUserService;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Uploads bundled demo pictures through the same services used by normal clients. */
@Service
@RequiredArgsConstructor
public class DemoDataImageService {

    public static final String IMAGE_MARKER_KEY = "demo-data.images.v1";

    private static final int EXPECTED_PROFILE_PICTURES = 40;
    private static final int EXPECTED_PET_PICTURES = 80;
    private static final String IMAGE_ROOT = "demo-data/images/";
    private static final String JPEG_CONTENT_TYPE = "image/jpeg";

    private final UserRepository userRepository;
    private final IUserService userService;
    private final IPetService petService;
    private final ICloudService cloudService;
    private final AppConfigRepository appConfigRepository;
    private final IAppConfigService appConfigService;
    private final JdbcTemplate jdbcTemplate;

    /**
     * This method deliberately is not transactional. Every cloud upload and entity update commits
     * independently, so another call can resume after an S3 failure instead of recreating the world.
     */
    public synchronized ImageSeedSummary seedMissingImages() {
        List<User> users = findDemoUsers();
        if (users.size() != EXPECTED_PROFILE_PICTURES) {
            throw new IllegalStateException(
                    "Demo image seeding requires exactly " + EXPECTED_PROFILE_PICTURES
                            + " demo users, but found " + users.size());
        }

        int profilePicturesAdded = 0;
        int petPicturesAdded = 0;

        for (User user : users) {
            if (user.getProfilePictureMediaId() == null) {
                UUID mediaId = uploadBundledImage(
                        IMAGE_ROOT + "users/" + user.getUsername() + ".jpg",
                        user.getUsername() + "-profile.jpg",
                        user.getUserId(),
                        MediaPurpose.PROFILE_PICTURE);
                attachProfilePicture(user, mediaId);
                profilePicturesAdded++;
            }

            List<Pet> pets = new ArrayList<>(petService.getPetsByUserId(user.getUserId()));
            pets.sort(Comparator.comparing(pet -> pet.getSpecies().name()));
            if (pets.size() != 2) {
                throw new IllegalStateException(
                        "Demo user " + user.getUsername() + " must have exactly two pets, but has " + pets.size());
            }
            for (Pet pet : pets) {
                if (petHasPicture(pet.getPetId())) {
                    continue;
                }
                String species = pet.getSpecies().name().toLowerCase(Locale.ROOT);
                UUID mediaId = uploadBundledImage(
                        IMAGE_ROOT + "pets/" + species + "/" + user.getUsername() + ".jpg",
                        user.getUsername() + "-" + species + ".jpg",
                        user.getUserId(),
                        MediaPurpose.PET_GALLERY);
                attachPetPicture(pet, mediaId);
                petPicturesAdded++;
            }
        }

        verifyAllImagesAttached();
        if (!appConfigRepository.existsById(IMAGE_MARKER_KEY)) {
            saveCompletionMarker();
        }
        return new ImageSeedSummary(profilePicturesAdded, petPicturesAdded);
    }

    private List<User> findDemoUsers() {
        List<UUID> ids = jdbcTemplate.query(
                "SELECT user_id FROM users WHERE deleted_at IS NULL AND email LIKE ? ORDER BY username",
                statement -> statement.setString(1, "%" + DemoDataSeedService.DEMO_EMAIL_SUFFIX),
                (resultSet, rowNumber) -> resultSet.getObject("user_id", UUID.class));
        List<User> users = new ArrayList<>(userRepository.findAllById(ids));
        users.sort(Comparator.comparing(User::getUsername));
        return users;
    }

    private UUID uploadBundledImage(
            String resourcePath,
            String originalFilename,
            UUID ownerId,
            MediaPurpose purpose) {
        try {
            ClassPathResource resource = new ClassPathResource(resourcePath);
            if (!resource.exists()) {
                throw new IllegalStateException("Missing bundled demo image: " + resourcePath);
            }
            byte[] bytes;
            try (InputStream input = resource.getInputStream()) {
                bytes = input.readAllBytes();
            }
            List<MediaUploadResponseDTO> uploaded = cloudService.uploadFiles(
                    List.of(new InMemoryMultipartFile(originalFilename, JPEG_CONTENT_TYPE, bytes)),
                    ownerId,
                    purpose);
            if (uploaded.size() != 1) {
                throw new IllegalStateException("Expected one uploaded demo image for " + resourcePath);
            }
            return uploaded.getFirst().getMediaId();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not upload bundled demo image: " + resourcePath, exception);
        }
    }

    private void attachProfilePicture(User user, UUID mediaId) {
        try {
            userService.updateUserById(
                    user.getUserId(),
                    UpdateUserProfileDTO.builder().profilePictureMediaId(mediaId).build());
            user.setProfilePictureMediaId(mediaId);
        } catch (RuntimeException exception) {
            cleanupUnattachedMedia(mediaId, user.getUserId(), exception);
            throw exception;
        }
    }

    private void attachPetPicture(Pet pet, UUID mediaId) {
        try {
            petService.partialUpdatePet(
                    pet.getPetId(),
                    UpdatePetDTO.builder()
                            .myPicturesMediaIds(new ArrayList<>(List.of(mediaId)))
                            .build());
        } catch (RuntimeException exception) {
            cleanupUnattachedMedia(mediaId, pet.getUserId(), exception);
            throw exception;
        }
    }

    private void cleanupUnattachedMedia(UUID mediaId, UUID ownerId, RuntimeException originalException) {
        try {
            cloudService.deleteFiles(List.of(mediaId), ownerId, false);
        } catch (RuntimeException cleanupException) {
            originalException.addSuppressed(cleanupException);
        }
    }

    private void verifyAllImagesAttached() {
        Long profileResult = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM users
                WHERE deleted_at IS NULL
                  AND email LIKE ?
                  AND profile_picture_media_id IS NOT NULL
                """, Long.class, "%" + DemoDataSeedService.DEMO_EMAIL_SUFFIX);
        Long petResult = jdbcTemplate.queryForObject("""
                SELECT COUNT(DISTINCT p.pet_id)
                FROM pets p
                JOIN users u ON u.user_id = p.user_id
                JOIN pets_pictures_media_ids picture ON picture.pet_id = p.pet_id
                WHERE p.deleted_at IS NULL
                  AND u.deleted_at IS NULL
                  AND u.email LIKE ?
                """, Long.class, "%" + DemoDataSeedService.DEMO_EMAIL_SUFFIX);
        long profilePictures = profileResult == null ? 0 : profileResult;
        long petPictures = petResult == null ? 0 : petResult;
        if (profilePictures != EXPECTED_PROFILE_PICTURES || petPictures != EXPECTED_PET_PICTURES) {
            throw new IllegalStateException(
                    "Demo image verification failed: expected " + EXPECTED_PROFILE_PICTURES
                            + " profile and " + EXPECTED_PET_PICTURES + " pet pictures, got "
                            + profilePictures + " and " + petPictures);
        }
    }

    private boolean petHasPicture(UUID petId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pets_pictures_media_ids WHERE pet_id = ?",
                Long.class,
                petId);
        return count != null && count > 0;
    }

    private void saveCompletionMarker() {
        ObjectNode value = JsonNodeFactory.instance.objectNode()
                .put("version", 1)
                .put("profilePictures", EXPECTED_PROFILE_PICTURES)
                .put("petPictures", EXPECTED_PET_PICTURES);
        appConfigService.upsertConfig(IMAGE_MARKER_KEY, value, null);
    }

    public record ImageSeedSummary(int profilePicturesAdded, int petPicturesAdded) {
    }

    private static final class InMemoryMultipartFile implements MultipartFile {
        private final String originalFilename;
        private final String contentType;
        private final byte[] content;

        private InMemoryMultipartFile(String originalFilename, String contentType, byte[] content) {
            this.originalFilename = originalFilename;
            this.contentType = contentType;
            this.content = content.clone();
        }

        @Override
        public String getName() {
            return "files";
        }

        @Override
        public String getOriginalFilename() {
            return originalFilename;
        }

        @Override
        public String getContentType() {
            return contentType;
        }

        @Override
        public boolean isEmpty() {
            return content.length == 0;
        }

        @Override
        public long getSize() {
            return content.length;
        }

        @Override
        public byte[] getBytes() {
            return content.clone();
        }

        @Override
        public InputStream getInputStream() {
            return new ByteArrayInputStream(content);
        }

        @Override
        public void transferTo(File destination) throws IOException {
            Files.write(destination.toPath(), content);
        }
    }
}
