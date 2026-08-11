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
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@AllArgsConstructor
@Transactional(rollbackOn = Exception.class)
@Slf4j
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
        String originalFilename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "file";
        String format = extractFileFormat(originalFilename);
        String sanitizedFilename = sanitizeFilename(originalFilename, format);
        byte[] content = file.getBytes();
        String contentType = validateFile(content, originalFilename, file.getContentType(), purpose);

        Media curMedia = Media.builder()
                .userId(userId)
                .format(format)
                .type(contentType)
                .purpose(purpose)
                .fileSizeBytes(content.length)
                .uploadedAt(Instant.now())
                .build();

        curMedia = mediaRepository.save(curMedia);

        String key = buildS3Key(contentType, curMedia.getMediaId(), sanitizedFilename);
        curMedia.setKey(key);
        curMedia = mediaRepository.save(curMedia);

        uploadToS3(content, key, contentType);

        return curMedia;
    }

    private String sanitizeFilename(String filename, String format) {
        String clean = filename.replaceAll("[^a-zA-Z0-9]", "");
        if (clean.isEmpty()) {
            clean = "file";
        }
        return format.isEmpty() ? clean : clean + "." + format;
    }

    private String extractFileFormat(String filename) {
        int lastDot = filename.lastIndexOf('.');
        return (lastDot != -1) ? filename.substring(lastDot + 1).toLowerCase() : "";
    }

    private String buildS3Key(String contentType, UUID mediaId, String filename) {
        String prefix = switch (contentType) {
            case "application/pdf" -> "doc/";
            case "image/jpeg", "image/png" -> "image/";
            case "video/mp4" -> "video/";
            default -> throw new InvalidMediaFile("Unsupported content type: " + contentType);
        };
        return prefix + mediaId + "-" + filename;
    }

    private void uploadToS3(byte[] content, String key, String contentType) {
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentLength(content.length);
        metadata.setContentType(contentType);
        s3Client.putObject(cloudStorageConfig.getBucketName(), key, new ByteArrayInputStream(content), metadata);
    }

    private String validateFile(byte[] content, String originalFilename, String declaredContentType,
                                MediaPurpose purpose) {
        String verifiedType = mediaService.validateUpload(content, originalFilename, declaredContentType, purpose);
        long size = content.length;
        if (verifiedType.startsWith("image/") && size > cloudStorageConfig.getMaxSize().get("image")) {
            throw new InvalidMediaFile("Image: " + originalFilename +
                    " is too large. Max allowed is " + cloudStorageConfig.getMaxSize().get("image") + " bytes.");

        } else if (verifiedType.startsWith("video/") && size > cloudStorageConfig.getMaxSize().get("video")) {
            throw new InvalidMediaFile("Video: " + originalFilename +
                    " is too large. Max allowed is " + cloudStorageConfig.getMaxSize().get("video") + " bytes.");
        } else if ("application/pdf".equals(verifiedType) && size > cloudStorageConfig.getMaxSize().get("application-pdf")) {
            throw new InvalidMediaFile("PDF: " + originalFilename +
                    " is too large. Max allowed is " + cloudStorageConfig.getMaxSize().get("application-pdf") + " bytes.");
        }
        return verifiedType;
    }
}
