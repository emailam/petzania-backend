package com.example.fauna.cloud.service.impl;

import com.amazonaws.HttpMethod;
import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.model.GeneratePresignedUrlRequest;
import com.example.fauna.cloud.constant.CloudConstants;
import com.example.fauna.cloud.repository.MediaRepository;
import com.example.fauna.cloud.model.entity.Media;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.cloud.model.exception.InvalidMediaFile;
import com.example.fauna.cloud.model.exception.MediaNotFound;
import com.example.fauna.cloud.service.contract.ICloudService;
import com.example.fauna.cloud.config.CloudStorageConfig;
import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.user.repository.UserRepository;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class MediaService {

    private static final Map<MediaPurpose, Integer> MAX_ATTACH_COUNT = Map.of(
            MediaPurpose.PROFILE_PICTURE, CloudConstants.MAX_PROFILE_PICTURES,
            MediaPurpose.PET_GALLERY, CloudConstants.MAX_PET_GALLERY_IMAGES,
            MediaPurpose.VACCINE_RECORD, CloudConstants.MAX_VACCINE_RECORDS,
            MediaPurpose.CHAT_ATTACHMENT, CloudConstants.MAX_CHAT_ATTACHMENTS
    );

    private static final Map<MediaPurpose, List<String>> ALLOWED_CONTENT_TYPES = Map.of(
            MediaPurpose.PROFILE_PICTURE, List.of("image/jpeg", "image/png"),
            MediaPurpose.PET_GALLERY, List.of("image/jpeg", "image/png"),
            MediaPurpose.VACCINE_RECORD, List.of("image/jpeg", "image/png", "application/pdf"),
            MediaPurpose.CHAT_ATTACHMENT, List.of("image/jpeg", "image/png", "application/pdf", "video/mp4")
    );

    private final MediaRepository mediaRepository;
    private final UserRepository userRepository;
    private final PetRepository petRepository;
    private final MessageRepository messageRepository;
    private final CloudStorageConfig cloudStorageConfig;
    private final AmazonS3 s3Client;
    private final ICloudService cloudService;

    public MediaService(MediaRepository mediaRepository,
                        UserRepository userRepository,
                        PetRepository petRepository,
                        MessageRepository messageRepository,
                        CloudStorageConfig cloudStorageConfig,
                        AmazonS3 s3Client,
                        @Lazy ICloudService cloudService) {
        this.mediaRepository = mediaRepository;
        this.userRepository = userRepository;
        this.petRepository = petRepository;
        this.messageRepository = messageRepository;
        this.cloudStorageConfig = cloudStorageConfig;
        this.s3Client = s3Client;
        this.cloudService = cloudService;
    }

    public String resolveUrl(UUID mediaId) {
        if (mediaId == null) {
            return null;
        }
        return mediaRepository.findById(mediaId)
                .map(this::resolveMediaUrl)
                .orElse(null);
    }

    public Map<UUID, String> resolveUrlMap(Collection<UUID> mediaIds) {
        if (mediaIds == null || mediaIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Media> mediaById = mediaRepository.findAllById(mediaIds).stream()
                .collect(Collectors.toMap(Media::getMediaId, Function.identity()));
        Map<UUID, String> urls = new HashMap<>();
        for (UUID mediaId : mediaIds) {
            Media media = mediaById.get(mediaId);
            if (media != null) {
                urls.put(mediaId, resolveMediaUrl(media));
            }
        }
        return urls;
    }

    public void assertMediaForPurpose(Collection<UUID> mediaIds, MediaPurpose purpose, UUID userId) {
        if (mediaIds == null) {
            return;
        }
        if (mediaIds.stream().anyMatch(Objects::isNull)) {
            throw new InvalidMediaFile("Media IDs cannot contain null values");
        }
        List<UUID> ids = mediaIds.stream().toList();
        if (ids.isEmpty()) {
            return;
        }
        if (ids.size() > maxAttachCount(purpose)) {
            throw new InvalidMediaFile(
                    "At most " + maxAttachCount(purpose) + " media items allowed for " + purpose.name());
        }
        if (new HashSet<>(ids).size() != ids.size()) {
            throw new InvalidMediaFile("Duplicate media IDs are not allowed");
        }
        for (UUID mediaId : ids) {
            Media media = mediaRepository.findById(mediaId)
                    .orElseThrow(() -> new MediaNotFound("Media not found with ID: " + mediaId));
            if (!userId.equals(media.getUserId())) {
                throw new UserAccessDenied("You can only use media that you uploaded");
            }
            if (media.getPurpose() != purpose) {
                throw new InvalidMediaFile(
                        "Media " + mediaId + " was uploaded for " + media.getPurpose() + ", not " + purpose);
            }
            requireAllowedForPurpose(purpose, media.getType());
        }
    }

    public void cleanupRemovedMedia(Collection<UUID> previousIds, Collection<UUID> currentIds, UUID userId) {
        if (previousIds == null || previousIds.isEmpty()) {
            return;
        }
        Set<UUID> keep = currentIds == null ? Set.of() : new HashSet<>(currentIds);
        List<UUID> removed = previousIds.stream()
                .filter(Objects::nonNull)
                .filter(id -> !keep.contains(id))
                .distinct()
                .toList();
        if (removed.isEmpty()) {
            return;
        }
        List<UUID> deletable = removed.stream()
                .filter(id -> !isReferenced(id))
                .toList();
        if (!deletable.isEmpty()) {
            cloudService.deleteFiles(deletable, userId, false);
        }
    }

    public int maxAttachCount(MediaPurpose purpose) {
        return MAX_ATTACH_COUNT.get(purpose);
    }

    public void assertContentTypeAllowed(MediaPurpose purpose, String contentType) {
        requireAllowedForPurpose(purpose, contentType);
    }

    public boolean isReferenced(UUID mediaId) {
        return userRepository.existsByProfilePictureMediaId(mediaId)
                || petRepository.existsByPictureMediaId(mediaId)
                || petRepository.existsByVaccineMediaId(mediaId)
                || messageRepository.existsByMediaId(mediaId);
    }

    private String resolveMediaUrl(Media media) {
        if (media.getPurpose() != MediaPurpose.CHAT_ATTACHMENT) {
            return cloudStorageConfig.getCdnUrl() + "/" + media.getKey();
        }

        Date expiration = Date.from(
                Instant.now().plus(CloudConstants.CHAT_ATTACHMENT_PRESIGNED_URL_TTL));
        GeneratePresignedUrlRequest request = new GeneratePresignedUrlRequest(
                cloudStorageConfig.getBucketName(), media.getKey())
                .withMethod(HttpMethod.GET)
                .withExpiration(expiration);
        return s3Client.generatePresignedUrl(request).toString();
    }

    private static void requireAllowedForPurpose(MediaPurpose purpose, String contentType) {
        if (contentType == null || !ALLOWED_CONTENT_TYPES.get(purpose).contains(contentType)) {
            throw new InvalidMediaFile(
                    "File type " + contentType + " is not allowed for " + purpose.name());
        }
    }
}
