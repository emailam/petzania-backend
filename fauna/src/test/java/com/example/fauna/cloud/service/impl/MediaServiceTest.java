package com.example.fauna.cloud.service.impl;

import com.amazonaws.HttpMethod;
import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.model.GeneratePresignedUrlRequest;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.net.MalformedURLException;
import java.net.URL;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MediaServiceTest {

    @Mock private MediaRepository mediaRepository;
    @Mock private UserRepository userRepository;
    @Mock private PetRepository petRepository;
    @Mock private MessageRepository messageRepository;
    @Mock private CloudStorageConfig cloudStorageConfig;
    @Mock private ICloudService cloudService;
    @Mock private AmazonS3 s3Client;

    private MediaService mediaService;

    @BeforeEach
    void setUp() {
        mediaService = new MediaService(mediaRepository, userRepository, petRepository,
                messageRepository, cloudStorageConfig, s3Client, cloudService);
    }

    @Test
    void resolveUrl_chatAttachment_returnsFiveMinutePresignedGetUrl() throws MalformedURLException {
        UUID mediaId = UUID.randomUUID();
        String key = "chat_attachment/" + mediaId + ".pdf";
        URL signedUrl = new URL("https://bucket.s3.amazonaws.com/" + key + "?signature=temporary");
        when(mediaRepository.findById(mediaId)).thenReturn(Optional.of(
                media(mediaId, key, MediaPurpose.CHAT_ATTACHMENT)));
        when(cloudStorageConfig.getBucketName()).thenReturn("private-media-bucket");
        when(s3Client.generatePresignedUrl(any(GeneratePresignedUrlRequest.class)))
                .thenReturn(signedUrl);
        Instant before = Instant.now();

        String resolved = mediaService.resolveUrl(mediaId);

        Instant after = Instant.now();
        assertEquals(signedUrl.toString(), resolved);
        ArgumentCaptor<GeneratePresignedUrlRequest> requestCaptor =
                ArgumentCaptor.forClass(GeneratePresignedUrlRequest.class);
        verify(s3Client).generatePresignedUrl(requestCaptor.capture());
        GeneratePresignedUrlRequest request = requestCaptor.getValue();
        assertEquals("private-media-bucket", request.getBucketName());
        assertEquals(key, request.getKey());
        assertEquals(HttpMethod.GET, request.getMethod());
        Instant expiration = request.getExpiration().toInstant();
        assertTrue(!expiration.isBefore(before.plus(Duration.ofMinutes(5).minusSeconds(1)))
                        && !expiration.isAfter(after.plus(Duration.ofMinutes(5))),
                "The presigned URL must expire five minutes after it is generated");
    }

    @Test
    void resolveUrl_nonChatMedia_returnsExactCdnUrlWithoutSigning() {
        UUID mediaId = UUID.randomUUID();
        String key = "pet_gallery/" + mediaId + ".jpg";
        when(mediaRepository.findById(mediaId)).thenReturn(Optional.of(
                media(mediaId, key, MediaPurpose.PET_GALLERY)));
        when(cloudStorageConfig.getCdnUrl()).thenReturn("https://cdn.example.com/media");

        assertEquals("https://cdn.example.com/media/" + key, mediaService.resolveUrl(mediaId));
        verifyNoInteractions(s3Client);
    }

    @Test
    void resolveUrlMap_mixedPurposes_signsOnlyChatAttachments() throws MalformedURLException {
        UUID chatId = UUID.randomUUID();
        UUID profileId = UUID.randomUUID();
        Media chat = media(chatId, "chat_attachment/chat.pdf", MediaPurpose.CHAT_ATTACHMENT);
        Media profile = media(profileId, "profile_picture/profile.jpg", MediaPurpose.PROFILE_PICTURE);
        URL signedUrl = new URL("https://bucket.s3.amazonaws.com/chat_attachment/chat.pdf?signature=temporary");
        when(mediaRepository.findAllById(List.of(chatId, profileId))).thenReturn(List.of(chat, profile));
        when(cloudStorageConfig.getBucketName()).thenReturn("private-media-bucket");
        when(cloudStorageConfig.getCdnUrl()).thenReturn("https://cdn.example.com/media");
        when(s3Client.generatePresignedUrl(any(GeneratePresignedUrlRequest.class)))
                .thenReturn(signedUrl);

        Map<UUID, String> urls = mediaService.resolveUrlMap(List.of(chatId, profileId));

        assertEquals(Map.of(
                chatId, signedUrl.toString(),
                profileId, "https://cdn.example.com/media/profile_picture/profile.jpg"), urls);
        ArgumentCaptor<GeneratePresignedUrlRequest> requestCaptor =
                ArgumentCaptor.forClass(GeneratePresignedUrlRequest.class);
        verify(s3Client).generatePresignedUrl(requestCaptor.capture());
        assertEquals("chat_attachment/chat.pdf", requestCaptor.getValue().getKey());
    }

    @Test
    void assertContentTypeAllowed_acceptsSupportedTypeForPurpose() {
        assertDoesNotThrow(() ->
                mediaService.assertContentTypeAllowed(MediaPurpose.PET_GALLERY, "image/jpeg"));
    }

    @Test
    void assertContentTypeAllowed_rejectsUnsupportedTypeForPurpose() {
        assertThrows(InvalidMediaFile.class,
                () -> mediaService.assertContentTypeAllowed(MediaPurpose.PROFILE_PICTURE, "application/pdf"));
    }

    @Test
    void assertContentTypeAllowed_rejectsMissingContentType() {
        assertThrows(InvalidMediaFile.class,
                () -> mediaService.assertContentTypeAllowed(MediaPurpose.PET_GALLERY, null));
    }

    @Test
    void assertContentTypeAllowed_rejectsVideoForPetGallery() {
        assertThrows(InvalidMediaFile.class,
                () -> mediaService.assertContentTypeAllowed(MediaPurpose.PET_GALLERY, "video/mp4"));
    }

    @Test
    void assertContentTypeAllowed_acceptsVideoForChatAttachment() {
        assertDoesNotThrow(() ->
                mediaService.assertContentTypeAllowed(MediaPurpose.CHAT_ATTACHMENT, "video/mp4"));
    }

    private Media media(UUID id, String key, MediaPurpose purpose) {
        return Media.builder()
                .mediaId(id)
                .key(key)
                .purpose(purpose)
                .build();
    }
}
