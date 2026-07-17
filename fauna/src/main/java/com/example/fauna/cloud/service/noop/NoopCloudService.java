package com.example.fauna._cloud.service.noop;

import com.example.fauna._cloud.repository.MediaRepository;
import com.example.fauna._cloud.model.dto.MediaUploadResponseDTO;
import com.example.fauna._cloud.model.entity.Media;
import com.example.fauna._cloud.model.enums.MediaPurpose;
import com.example.fauna._cloud.model.exception.InvalidMediaFile;
import com.example.fauna._cloud.model.exception.MediaNotFound;
import com.example.fauna._cloud.service.contract.ICloudService;
import com.example.fauna._cloud.service.impl.MediaService;
import com.example.fauna.user.UserAccessDenied;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@AllArgsConstructor
@Profile("dev")
@Transactional
@Slf4j
public class NoopCloudService implements ICloudService {

    private final MediaRepository mediaRepository;
    private final MediaService mediaService;

    @Override
    public List<MediaUploadResponseDTO> uploadFiles(List<MultipartFile> files, UUID userId, MediaPurpose purpose) {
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
                    .url(mediaService.resolveUrls(List.of(media.getMediaId())).getFirst())
                    .build());
        }
        return responses;
    }

    @Override
    public void deleteFiles(List<UUID> mediaIds, UUID requesterUserId, boolean isAdmin) {
        for (UUID mediaId : mediaIds) {
            Media media = mediaRepository.findById(mediaId)
                    .orElseThrow(() -> new MediaNotFound("Media not found with ID: " + mediaId));
            if (!isAdmin && (requesterUserId == null || !requesterUserId.equals(media.getUserId()))) {
                throw new UserAccessDenied("You can only delete your own media");
            }
            mediaRepository.delete(media);
            log.info("[NOOP CLOUD] Soft deleted media with id: {}", mediaId);
        }
    }

    private Media uploadAndSaveMedia(MultipartFile file, UUID userId, MediaPurpose purpose) {
        String contentType;
        try {
            contentType = mediaService.validateUpload(file, purpose);
        } catch (IOException e) {
            throw new InvalidMediaFile("Unable to read uploaded file.");
        }
        log.info("[NOOP CLOUD] Pretending to upload file: '{}' (size: {}) for {}",
                file.getOriginalFilename(), file.getSize(), purpose);
        Media media = Media.builder()
                .userId(userId)
                .format("noop")
                .type(contentType)
                .purpose(purpose)
                .fileSizeBytes(file.getSize())
                .uploadedAt(Instant.now())
                .key("noop/" + file.getOriginalFilename())
                .build();
        return mediaRepository.save(media);
    }
}
