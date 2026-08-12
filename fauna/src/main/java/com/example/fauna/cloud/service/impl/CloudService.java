package com.example.fauna.cloud.service.impl;

import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.example.fauna.cloud.model.dto.MediaUploadResponseDTO;
import com.example.fauna.cloud.model.entity.Media;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.cloud.model.exception.InvalidMediaFile;
import com.example.fauna.cloud.model.exception.MediaNotFound;
import com.example.fauna.cloud.repository.MediaRepository;
import com.example.fauna.cloud.service.contract.ICloudService;
import com.example.fauna.cloud.config.CloudStorageConfig;
import com.example.fauna._common.model.exception.UserAccessDenied;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@AllArgsConstructor
@Transactional(rollbackOn = Exception.class)
public class CloudService implements ICloudService {

    private final MediaRepository mediaRepository;
    private final AmazonS3 s3Client;
    private final CloudStorageConfig cloudStorageConfig;
    private final MediaService mediaService;

    @Override
    public List<MediaUploadResponseDTO> uploadFiles(List<MultipartFile> files, UUID userId, MediaPurpose purpose) throws IOException {
        if (files.stream().filter(f -> !f.isEmpty()).count() > mediaService.maxAttachCount(purpose)) {
            throw new InvalidMediaFile(
                    "At most " + mediaService.maxAttachCount(purpose) + " file(s) allowed per upload for " + purpose);
        }
        List<MediaUploadResponseDTO> responses = new ArrayList<>();
        for (MultipartFile file : files) {
            if (file.isEmpty()) {
                continue;
            }
            Media media = uploadAndSaveMedia(file, userId, purpose);
            responses.add(MediaUploadResponseDTO.builder()
                    .mediaId(media.getMediaId())
                    .url(mediaService.resolveUrl(media.getMediaId()))
                    .build());
        }
        return responses;
    }

    @Override
    public void deleteFiles(List<UUID> mediaIds, UUID requesterUserId, boolean isAdmin) {
        List<Media> toDelete = new ArrayList<>();
        for (UUID mediaId : mediaIds) {
            Media media = mediaRepository.findById(mediaId)
                    .orElseThrow(() -> new MediaNotFound("Media not found with ID: " + mediaId));
            if (!isAdmin && (requesterUserId == null || !requesterUserId.equals(media.getUserId()))) {
                throw new UserAccessDenied("You can only delete your own media");
            }
            if (mediaService.isReferenced(mediaId)) {
                throw new InvalidMediaFile("Media is still attached and cannot be deleted");
            }
            toDelete.add(media);
        }
        for (Media media : toDelete) {
            mediaRepository.delete(media);
            s3Client.deleteObject(cloudStorageConfig.getBucketName(), media.getKey());
        }
    }

    private Media uploadAndSaveMedia(MultipartFile file, UUID userId, MediaPurpose purpose) throws IOException {
        String contentType = file.getContentType();
        mediaService.assertContentTypeAllowed(purpose, contentType);
        validateFileSize(file, contentType);
        String format = extensionFor(contentType);

        Media curMedia = Media.builder()
                .userId(userId)
                .format(format)
                .type(contentType)
                .purpose(purpose)
                .fileSizeBytes(file.getSize())
                .uploadedAt(Instant.now())
                .build();

        curMedia = mediaRepository.save(curMedia);

        String key = buildS3Key(purpose, curMedia.getMediaId(), format);
        curMedia.setKey(key);
        curMedia = mediaRepository.save(curMedia);

        uploadToS3(file, key, contentType);

        return curMedia;
    }

    private String extensionFor(String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "application/pdf" -> "pdf";
            case "video/mp4" -> "mp4";
            default -> throw new InvalidMediaFile("Unsupported content type: " + contentType);
        };
    }

    private String buildS3Key(MediaPurpose purpose, UUID mediaId, String format) {
        return purpose.name().toLowerCase(Locale.ROOT) + "/" + mediaId + "." + format;
    }

    private void uploadToS3(MultipartFile file, String key, String contentType) throws IOException {
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentLength(file.getSize());
        metadata.setContentType(contentType);
        try (InputStream inputStream = file.getInputStream()) {
            s3Client.putObject(cloudStorageConfig.getBucketName(), key, inputStream, metadata);
        }
    }

    private void validateFileSize(MultipartFile file, String contentType) {
        String sizeKey = switch (contentType) {
            case "image/jpeg", "image/png" -> "image";
            case "video/mp4" -> "video";
            case "application/pdf" -> "application-pdf";
            default -> throw new InvalidMediaFile("Unsupported content type: " + contentType);
        };
        long maxSize = cloudStorageConfig.getMaxSize().get(sizeKey);
        if (file.getSize() > maxSize) {
            throw new InvalidMediaFile(
                    "File is too large. Max allowed is " + maxSize + " bytes.");
        }
    }
}
