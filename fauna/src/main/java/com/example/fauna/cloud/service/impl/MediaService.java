package com.example.fauna.cloud.service.impl;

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
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class MediaService {

    private static final Map<MediaPurpose, Integer> MAX_ATTACH_COUNT = Map.of(
            MediaPurpose.PROFILE_PICTURE, 1,
            MediaPurpose.PET_GALLERY, CloudConstants.MAX_PET_GALLERY_IMAGES,
            MediaPurpose.VACCINE_RECORD, CloudConstants.MAX_VACCINE_RECORDS,
            MediaPurpose.CHAT_ATTACHMENT, 1
    );

    private static final Map<MediaPurpose, List<String>> ALLOWED_CONTENT_TYPES = Map.of(
            MediaPurpose.PROFILE_PICTURE, List.of("image/jpeg", "image/png"),
            MediaPurpose.PET_GALLERY, List.of("image/jpeg", "image/png", "video/mp4"),
            MediaPurpose.VACCINE_RECORD, List.of("image/jpeg", "image/png", "application/pdf"),
            MediaPurpose.CHAT_ATTACHMENT, List.of("image/jpeg", "image/png", "application/pdf", "video/mp4")
    );

    private static final Set<String> BLOCKED_EXTENSIONS = Set.of(
            "exe", "bat", "cmd", "com", "scr", "ps1", "sh", "bash", "js", "mjs", "html", "htm",
            "svg", "php", "asp", "aspx", "jsp", "jar", "war", "dll", "vbs", "msi", "apk"
    );

    private final MediaRepository mediaRepository;
    private final UserRepository userRepository;
    private final PetRepository petRepository;
    private final MessageRepository messageRepository;
    private final CloudStorageConfig cloudStorageConfig;
    private final ICloudService cloudService;

    public MediaService(MediaRepository mediaRepository,
                        UserRepository userRepository,
                        PetRepository petRepository,
                        MessageRepository messageRepository,
                        CloudStorageConfig cloudStorageConfig,
                        @Lazy ICloudService cloudService) {
        this.mediaRepository = mediaRepository;
        this.userRepository = userRepository;
        this.petRepository = petRepository;
        this.messageRepository = messageRepository;
        this.cloudStorageConfig = cloudStorageConfig;
        this.cloudService = cloudService;
    }

    public String resolveUrl(UUID mediaId) {
        if (mediaId == null) {
            return null;
        }
        List<String> urls = resolveUrls(List.of(mediaId));
        return urls.isEmpty() ? null : urls.getFirst();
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
                urls.put(mediaId, cloudStorageConfig.getCdnUrl() + "/" + media.getKey());
            }
        }
        return urls;
    }

    public List<String> resolveUrls(List<UUID> mediaIds) {
        if (mediaIds == null || mediaIds.isEmpty()) {
            return List.of();
        }
        Map<UUID, Media> mediaById = mediaRepository.findAllById(mediaIds).stream()
                .collect(Collectors.toMap(Media::getMediaId, Function.identity()));
        return mediaIds.stream()
                .map(mediaById::get)
                .filter(Objects::nonNull)
                .map(media -> cloudStorageConfig.getCdnUrl() + "/" + media.getKey())
                .toList();
    }

    public void assertMediaForPurpose(Collection<UUID> mediaIds, MediaPurpose purpose, UUID userId) {
        if (mediaIds == null) {
            return;
        }
        List<UUID> ids = mediaIds.stream().filter(Objects::nonNull).toList();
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

    public String validateUpload(MultipartFile file, MediaPurpose purpose) throws IOException {
        requireNonEmpty(file);
        requireSafeFilename(file.getOriginalFilename());

        byte[] header = file.getInputStream().readNBytes(16);
        rejectDangerousBytes(header);

        String type = requireDetectedType(header);
        requireMatchingDeclaredType(file.getContentType(), type);
        requireAllowedForPurpose(purpose, type);
        return type;
    }

    public static String detectContentType(byte[] header) {
        if (header.length >= 3 && header[0] == (byte) 0xFF && header[1] == (byte) 0xD8 && header[2] == (byte) 0xFF) {
            return "image/jpeg";
        }
        if (header.length >= 8
                && header[0] == (byte) 0x89 && header[1] == 0x50 && header[2] == 0x4E && header[3] == 0x47
                && header[4] == 0x0D && header[5] == 0x0A && header[6] == 0x1A && header[7] == 0x0A) {
            return "image/png";
        }
        if (header.length >= 4
                && header[0] == 0x25 && header[1] == 0x50 && header[2] == 0x44 && header[3] == 0x46) {
            return "application/pdf";
        }
        if (header.length >= 8
                && header[4] == 0x66 && header[5] == 0x74 && header[6] == 0x79 && header[7] == 0x70) {
            return "video/mp4";
        }
        return null;
    }

    public boolean isReferenced(UUID mediaId) {
        return userRepository.existsByProfilePictureMediaId(mediaId)
                || petRepository.existsByPictureMediaId(mediaId)
                || petRepository.existsByVaccineMediaId(mediaId)
                || messageRepository.existsByMediaId(mediaId);
    }

    private static void requireNonEmpty(MultipartFile file) {
        if (file.isEmpty()) {
            throw new InvalidMediaFile("Empty file not allowed.");
        }
    }

    private static void requireSafeFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return;
        }
        String normalized = filename.replace('\\', '/');
        if (normalized.contains("..") || normalized.contains("/") || normalized.contains("\0")) {
            throw new InvalidMediaFile("Invalid file name.");
        }
        for (String part : normalized.split("\\.")) {
            if (BLOCKED_EXTENSIONS.contains(part.toLowerCase(Locale.ROOT))) {
                throw new InvalidMediaFile("File extension is not allowed: ." + part);
            }
        }
    }

    private static void rejectDangerousBytes(byte[] header) {
        if (header.length >= 2 && header[0] == 0x4D && header[1] == 0x5A) {
            throw new InvalidMediaFile("Executable files are not allowed.");
        }
        if (header.length >= 4 && header[0] == 0x7F && header[1] == 0x45 && header[2] == 0x4C && header[3] == 0x46) {
            throw new InvalidMediaFile("Executable files are not allowed.");
        }
        if (header.length >= 2 && header[0] == 0x3C) {
            char second = (char) header[1];
            if (second == '!' || second == '?' || second == 'h' || second == 'H' || second == 's' || second == 'S') {
                throw new InvalidMediaFile("Markup or script files are not allowed.");
            }
        }
        if (header.length >= 4 && header[0] == 0x50 && header[1] == 0x4B && header[2] == 0x03 && header[3] == 0x04) {
            throw new InvalidMediaFile("Archive files are not allowed.");
        }
    }

    private static String requireDetectedType(byte[] header) {
        String type = detectContentType(header);
        if (type == null) {
            throw new InvalidMediaFile("File content is not a supported image, video, or PDF.");
        }
        return type;
    }

    private static void requireMatchingDeclaredType(String declaredType, String detectedType) {
        if (declaredType != null && !detectedType.equals(declaredType)) {
            throw new InvalidMediaFile(
                    "File content does not match declared type. Declared: " + declaredType + ", detected: " + detectedType);
        }
    }

    private static void requireAllowedForPurpose(MediaPurpose purpose, String contentType) {
        if (contentType == null || !ALLOWED_CONTENT_TYPES.get(purpose).contains(contentType)) {
            throw new InvalidMediaFile(
                    "File type " + contentType + " is not allowed for " + purpose.name());
        }
    }
}
