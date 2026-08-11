package com.example.fauna.cloud.service.impl;

import com.amazonaws.services.s3.AmazonS3;
import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna.cloud.config.CloudStorageConfig;
import com.example.fauna.cloud.model.dto.MediaUploadResponseDTO;
import com.example.fauna.cloud.model.entity.Media;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.cloud.model.exception.InvalidMediaFile;
import com.example.fauna.cloud.model.exception.MediaNotFound;
import com.example.fauna.cloud.repository.MediaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CloudServiceTest {

    @Mock private MediaRepository mediaRepository;
    @Mock private AmazonS3 s3Client;
    @Mock private CloudStorageConfig cloudStorageConfig;
    @Mock private MediaService mediaService;
    @InjectMocks private CloudService cloudService;

    private static final byte[] JPEG_HEADER = new byte[]{
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 0x4A, 0x46
    };

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    @Test
    void uploadFiles_returnsMediaIdAndUrl() throws IOException {
        UUID userId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("files", "photo.jpg", "image/jpeg", JPEG_HEADER);

        when(mediaService.maxAttachCount(MediaPurpose.PET_GALLERY)).thenReturn(5);
        when(mediaService.validateUpload(any(byte[].class), any(), any(), eq(MediaPurpose.PET_GALLERY)))
                .thenReturn("image/jpeg");
        when(cloudStorageConfig.getMaxSize()).thenReturn(Map.of("image", 10_000_000L));
        when(cloudStorageConfig.getBucketName()).thenReturn("bucket");
        when(mediaRepository.save(any())).thenAnswer(invocation -> {
            Media saved = invocation.getArgument(0);
            if (saved.getMediaId() == null) {
                saved.setMediaId(UUID.randomUUID());
            }
            return saved;
        });
        when(mediaService.resolveUrl(any())).thenReturn("http://cdn/image/photo.jpg");

        List<MediaUploadResponseDTO> responses = cloudService.uploadFiles(
                List.of(file), userId, MediaPurpose.PET_GALLERY);

        assertEquals(1, responses.size());
        assertNotNull(responses.get(0).getMediaId());
        assertEquals("http://cdn/image/photo.jpg", responses.get(0).getUrl());
        verify(s3Client).putObject(eq("bucket"), anyString(), any(), any());
    }

    @Test
    void uploadFiles_exceedsMaxCount_throws() {
        UUID userId = UUID.randomUUID();
        MockMultipartFile f1 = new MockMultipartFile("files", "a.jpg", "image/jpeg", JPEG_HEADER);
        MockMultipartFile f2 = new MockMultipartFile("files", "b.jpg", "image/jpeg", JPEG_HEADER);
        when(mediaService.maxAttachCount(MediaPurpose.PROFILE_PICTURE)).thenReturn(1);

        assertThrows(InvalidMediaFile.class,
                () -> cloudService.uploadFiles(List.of(f1, f2), userId, MediaPurpose.PROFILE_PICTURE));
        verifyNoInteractions(s3Client);
    }

    @Test
    void uploadFiles_skipsEmptyFiles() throws IOException {
        UUID userId = UUID.randomUUID();
        MockMultipartFile empty = new MockMultipartFile("files", "empty.jpg", "image/jpeg", new byte[0]);
        MockMultipartFile file = new MockMultipartFile("files", "photo.jpg", "image/jpeg", JPEG_HEADER);

        when(mediaService.maxAttachCount(MediaPurpose.PET_GALLERY)).thenReturn(5);
        when(mediaService.validateUpload(any(byte[].class), any(), any(), eq(MediaPurpose.PET_GALLERY)))
                .thenReturn("image/jpeg");
        when(cloudStorageConfig.getMaxSize()).thenReturn(Map.of("image", 10_000_000L));
        when(cloudStorageConfig.getBucketName()).thenReturn("bucket");
        when(mediaRepository.save(any())).thenAnswer(invocation -> {
            Media saved = invocation.getArgument(0);
            if (saved.getMediaId() == null) {
                saved.setMediaId(UUID.randomUUID());
            }
            return saved;
        });
        when(mediaService.resolveUrl(any())).thenReturn("http://cdn/image/photo.jpg");

        List<MediaUploadResponseDTO> responses = cloudService.uploadFiles(
                List.of(empty, file), userId, MediaPurpose.PET_GALLERY);

        assertEquals(1, responses.size());
    }

    @Test
    void deleteFiles_ownerCanDelete() {
        UUID ownerId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();
        Media media = Media.builder().mediaId(mediaId).userId(ownerId).key("image/key").build();
        when(mediaRepository.findById(mediaId)).thenReturn(Optional.of(media));
        when(mediaService.isReferenced(mediaId)).thenReturn(false);
        when(cloudStorageConfig.getBucketName()).thenReturn("bucket");

        assertDoesNotThrow(() -> cloudService.deleteFiles(List.of(mediaId), ownerId, false));
        var inOrder = inOrder(mediaRepository, s3Client);
        inOrder.verify(mediaRepository).delete(media);
        inOrder.verify(s3Client).deleteObject("bucket", "image/key");
    }

    @Test
    void deleteFiles_otherUserCannotDelete() {
        UUID mediaId = UUID.randomUUID();
        Media media = Media.builder().mediaId(mediaId).userId(UUID.randomUUID()).key("image/key").build();
        when(mediaRepository.findById(mediaId)).thenReturn(Optional.of(media));

        assertThrows(UserAccessDenied.class,
                () -> cloudService.deleteFiles(List.of(mediaId), UUID.randomUUID(), false));
        verify(s3Client, never()).deleteObject(anyString(), anyString());
    }

    @Test
    void deleteFiles_adminCanDeleteAny() {
        UUID mediaId = UUID.randomUUID();
        Media media = Media.builder().mediaId(mediaId).userId(UUID.randomUUID()).key("image/key").build();
        when(mediaRepository.findById(mediaId)).thenReturn(Optional.of(media));
        when(mediaService.isReferenced(mediaId)).thenReturn(false);
        when(cloudStorageConfig.getBucketName()).thenReturn("bucket");

        assertDoesNotThrow(() -> cloudService.deleteFiles(List.of(mediaId), null, true));
        verify(mediaRepository).delete(media);
    }

    @Test
    void deleteFiles_stillReferenced_throwsWithoutDelete() {
        UUID ownerId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();
        Media media = Media.builder().mediaId(mediaId).userId(ownerId).key("image/key").build();
        when(mediaRepository.findById(mediaId)).thenReturn(Optional.of(media));
        when(mediaService.isReferenced(mediaId)).thenReturn(true);

        assertThrows(InvalidMediaFile.class,
                () -> cloudService.deleteFiles(List.of(mediaId), ownerId, false));
        verify(mediaRepository, never()).delete(any());
        verify(s3Client, never()).deleteObject(anyString(), anyString());
    }

    @Test
    void deleteFiles_notFound_throws() {
        UUID mediaId = UUID.randomUUID();
        when(mediaRepository.findById(mediaId)).thenReturn(Optional.empty());
        assertThrows(MediaNotFound.class,
                () -> cloudService.deleteFiles(List.of(mediaId), UUID.randomUUID(), false));
    }

    @Test
    void uploadFiles_oversizeImage_throwsWithoutS3Put() throws IOException {
        UUID userId = UUID.randomUUID();
        byte[] big = new byte[200];
        System.arraycopy(JPEG_HEADER, 0, big, 0, JPEG_HEADER.length);
        MockMultipartFile file = new MockMultipartFile("files", "big.jpg", "image/jpeg", big);

        when(mediaService.maxAttachCount(MediaPurpose.PET_GALLERY)).thenReturn(5);
        when(mediaService.validateUpload(any(byte[].class), any(), any(), eq(MediaPurpose.PET_GALLERY)))
                .thenReturn("image/jpeg");
        when(cloudStorageConfig.getMaxSize()).thenReturn(Map.of("image", 100L));

        assertThrows(InvalidMediaFile.class,
                () -> cloudService.uploadFiles(List.of(file), userId, MediaPurpose.PET_GALLERY));
        verify(mediaRepository, never()).save(any());
        verifyNoInteractions(s3Client);
    }

    @Test
    void uploadFiles_oversizePdf_throwsWithoutS3Put() throws IOException {
        UUID userId = UUID.randomUUID();
        byte[] big = new byte[200];
        big[0] = 0x25;
        big[1] = 0x50;
        big[2] = 0x44;
        big[3] = 0x46;
        MockMultipartFile file = new MockMultipartFile("files", "big.pdf", "application/pdf", big);

        when(mediaService.maxAttachCount(MediaPurpose.VACCINE_RECORD)).thenReturn(3);
        when(mediaService.validateUpload(any(byte[].class), any(), any(), eq(MediaPurpose.VACCINE_RECORD)))
                .thenReturn("application/pdf");
        when(cloudStorageConfig.getMaxSize()).thenReturn(Map.of("application-pdf", 100L));

        assertThrows(InvalidMediaFile.class,
                () -> cloudService.uploadFiles(List.of(file), userId, MediaPurpose.VACCINE_RECORD));
        verifyNoInteractions(s3Client);
    }

    @Test
    void uploadFiles_s3PutFails_propagates() throws IOException {
        UUID userId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("files", "photo.jpg", "image/jpeg", JPEG_HEADER);

        when(mediaService.maxAttachCount(MediaPurpose.PET_GALLERY)).thenReturn(5);
        when(mediaService.validateUpload(any(byte[].class), any(), any(), eq(MediaPurpose.PET_GALLERY)))
                .thenReturn("image/jpeg");
        when(cloudStorageConfig.getMaxSize()).thenReturn(Map.of("image", 10_000_000L));
        when(cloudStorageConfig.getBucketName()).thenReturn("bucket");
        when(mediaRepository.save(any())).thenAnswer(invocation -> {
            Media saved = invocation.getArgument(0);
            if (saved.getMediaId() == null) {
                saved.setMediaId(UUID.randomUUID());
            }
            return saved;
        });
        when(s3Client.putObject(anyString(), anyString(), any(), any()))
                .thenThrow(new RuntimeException("s3 down"));

        assertThrows(RuntimeException.class,
                () -> cloudService.uploadFiles(List.of(file), userId, MediaPurpose.PET_GALLERY));
        verify(mediaRepository, atLeastOnce()).save(any());
        verify(mediaService, never()).resolveUrl(any());
    }
}
