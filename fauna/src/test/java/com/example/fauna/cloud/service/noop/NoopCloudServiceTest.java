package com.example.fauna.cloud.service.noop;

import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna.cloud.model.dto.MediaUploadResponseDTO;
import com.example.fauna.cloud.model.entity.Media;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.cloud.repository.MediaRepository;
import com.example.fauna.cloud.service.impl.MediaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class NoopCloudServiceTest {

    @Mock private MediaRepository mediaRepository;
    @Mock private MediaService mediaService;
    @InjectMocks private NoopCloudService noopCloudService;
    private MultipartFile multipartFile;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        multipartFile = mock(MultipartFile.class);
    }

    @Test
    void uploadFiles_ReturnsMediaIdAndUrl() throws Exception {
        UUID userId = UUID.randomUUID();
        when(multipartFile.isEmpty()).thenReturn(false);
        when(multipartFile.getContentType()).thenReturn("image/jpeg");
        when(multipartFile.getSize()).thenReturn(42L);
        when(multipartFile.getOriginalFilename()).thenReturn("testfile.txt");
        when(multipartFile.getInputStream()).thenReturn(new java.io.ByteArrayInputStream(
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0, 0, 0}));
        when(mediaRepository.save(any())).thenAnswer(invocation -> {
            Media saved = invocation.getArgument(0);
            if (saved.getMediaId() == null) {
                saved.setMediaId(UUID.randomUUID());
            }
            return saved;
        });
        when(mediaService.maxAttachCount(any())).thenReturn(10);
        when(mediaService.validateUpload(any(), eq(MediaPurpose.PET_GALLERY))).thenReturn("image/jpeg");
        when(mediaService.resolveUrls(any())).thenReturn(List.of("http://cdn/noop/testfile.txt"));

        List<MediaUploadResponseDTO> responses = noopCloudService.uploadFiles(
                List.of(multipartFile), userId, MediaPurpose.PET_GALLERY);

        assertEquals(1, responses.size());
        assertNotNull(responses.get(0).getMediaId());
        assertEquals("http://cdn/noop/testfile.txt", responses.get(0).getUrl());
    }

    @Test
    void deleteFiles_ownerCanDelete() {
        UUID ownerId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();
        Media media = Media.builder().mediaId(mediaId).userId(ownerId).purpose(MediaPurpose.PET_GALLERY).build();
        when(mediaRepository.findById(mediaId)).thenReturn(Optional.of(media));

        assertDoesNotThrow(() -> noopCloudService.deleteFiles(List.of(mediaId), ownerId, false));
        verify(mediaRepository).delete(media);
    }

    @Test
    void deleteFiles_otherUserCannotDelete() {
        UUID mediaId = UUID.randomUUID();
        Media media = Media.builder().mediaId(mediaId).userId(UUID.randomUUID()).purpose(MediaPurpose.PET_GALLERY).build();
        when(mediaRepository.findById(mediaId)).thenReturn(Optional.of(media));

        assertThrows(UserAccessDenied.class,
                () -> noopCloudService.deleteFiles(List.of(mediaId), UUID.randomUUID(), false));
    }

    @Test
    void deleteFiles_adminCanDeleteAny() {
        UUID mediaId = UUID.randomUUID();
        Media media = Media.builder().mediaId(mediaId).userId(UUID.randomUUID()).purpose(MediaPurpose.PET_GALLERY).build();
        when(mediaRepository.findById(mediaId)).thenReturn(Optional.of(media));

        assertDoesNotThrow(() -> noopCloudService.deleteFiles(List.of(mediaId), null, true));
        verify(mediaRepository).delete(media);
    }
}
