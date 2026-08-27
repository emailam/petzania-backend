package com.example.fauna.cloud.service.impl;

import com.example.fauna._common.model.exception.UserAccessDenied;
import com.amazonaws.services.s3.AmazonS3;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.cloud.config.CloudStorageConfig;
import com.example.fauna.cloud.model.entity.Media;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.cloud.model.exception.InvalidMediaFile;
import com.example.fauna.cloud.repository.MediaRepository;
import com.example.fauna.cloud.service.contract.ICloudService;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Covers the media trust boundary: {@code assertMediaForPurpose} (ownership / purpose / count /
 * duplicates) and {@code cleanupRemovedMedia} (orphan deletion vs. referenced media). These guard
 * every attach flow (pets, profile, chat) and were previously untested.
 */
@ExtendWith(MockitoExtension.class)
class MediaServiceAttachTest {

    @Mock private MediaRepository mediaRepository;
    @Mock private UserRepository userRepository;
    @Mock private PetRepository petRepository;
    @Mock private MessageRepository messageRepository;
    @Mock private CloudStorageConfig cloudStorageConfig;
    @Mock private ICloudService cloudService;
    @Mock private AmazonS3 s3Client;

    private MediaService mediaService;

    private final UUID owner = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        mediaService = new MediaService(mediaRepository, userRepository, petRepository,
                messageRepository, cloudStorageConfig, s3Client, cloudService);
    }

    private Media media(UUID id, UUID userId, MediaPurpose purpose, String type) {
        return Media.builder().mediaId(id).userId(userId).key("k/" + id).type(type)
                .format("jpg").purpose(purpose).fileSizeBytes(1024L).build();
    }

    @Test
    void assertMediaForPurpose_validOwnedMatchingPurpose_passes() {
        UUID id = UUID.randomUUID();
        when(mediaRepository.findById(id)).thenReturn(Optional.of(
                media(id, owner, MediaPurpose.PET_GALLERY, "image/jpeg")));
        assertDoesNotThrow(() ->
                mediaService.assertMediaForPurpose(List.of(id), MediaPurpose.PET_GALLERY, owner));
    }

    @Test
    void assertMediaForPurpose_wrongOwner_throwsUserAccessDenied() {
        UUID id = UUID.randomUUID();
        when(mediaRepository.findById(id)).thenReturn(Optional.of(
                media(id, UUID.randomUUID(), MediaPurpose.PET_GALLERY, "image/jpeg")));
        assertThrows(UserAccessDenied.class, () ->
                mediaService.assertMediaForPurpose(List.of(id), MediaPurpose.PET_GALLERY, owner));
    }

    @Test
    void assertMediaForPurpose_wrongPurpose_throwsInvalidMediaFile() {
        UUID id = UUID.randomUUID();
        when(mediaRepository.findById(id)).thenReturn(Optional.of(
                media(id, owner, MediaPurpose.VACCINE_RECORD, "image/jpeg")));
        assertThrows(InvalidMediaFile.class, () ->
                mediaService.assertMediaForPurpose(List.of(id), MediaPurpose.PET_GALLERY, owner));
    }

    @Test
    void assertMediaForPurpose_exceedsCount_throwsInvalidMediaFile() {
        // PROFILE_PICTURE allows only 1; two ids should be rejected before any lookup.
        assertThrows(InvalidMediaFile.class, () -> mediaService.assertMediaForPurpose(
                List.of(UUID.randomUUID(), UUID.randomUUID()), MediaPurpose.PROFILE_PICTURE, owner));
    }

    @Test
    void assertMediaForPurpose_duplicateIds_throwsInvalidMediaFile() {
        UUID id = UUID.randomUUID();
        assertThrows(InvalidMediaFile.class, () ->
                mediaService.assertMediaForPurpose(List.of(id, id), MediaPurpose.PET_GALLERY, owner));
    }

    @Test
    void assertMediaForPurpose_nullId_throwsInvalidMediaFile() {
        List<UUID> ids = new ArrayList<>();
        ids.add(UUID.randomUUID());
        ids.add(null);

        assertThrows(InvalidMediaFile.class, () ->
                mediaService.assertMediaForPurpose(ids, MediaPurpose.PET_GALLERY, owner));
    }

    @Test
    void cleanupRemovedMedia_deletesOrphanedRemovedMedia() {
        UUID removed = UUID.randomUUID();
        when(userRepository.existsByProfilePictureMediaId(removed)).thenReturn(false);
        when(petRepository.existsByPictureMediaId(removed)).thenReturn(false);
        when(petRepository.existsByVaccineMediaId(removed)).thenReturn(false);
        when(messageRepository.existsByMediaId(removed)).thenReturn(false);

        mediaService.cleanupRemovedMedia(List.of(removed), List.of(), owner);

        verify(cloudService).deleteFiles(eq(List.of(removed)), eq(owner), anyBoolean());
    }

    @Test
    void cleanupRemovedMedia_keepsStillReferencedMedia() {
        UUID removed = UUID.randomUUID();
        // Still referenced by a profile picture -> must not be deleted.
        when(userRepository.existsByProfilePictureMediaId(removed)).thenReturn(true);

        mediaService.cleanupRemovedMedia(List.of(removed), List.of(), owner);

        verify(cloudService, never()).deleteFiles(any(), any(), anyBoolean());
    }

    @Test
    void cleanupRemovedMedia_ignoresMediaStillPresent() {
        UUID kept = UUID.randomUUID();
        // Present in both previous and current -> not removed, no delete, no reference lookups.
        mediaService.cleanupRemovedMedia(List.of(kept), List.of(kept), owner);
        verify(cloudService, never()).deleteFiles(any(), any(), anyBoolean());
    }
}
