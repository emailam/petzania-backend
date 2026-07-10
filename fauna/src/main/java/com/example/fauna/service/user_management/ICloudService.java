package com.example.fauna.service.user_management;

import com.example.fauna.model.dto.media.MediaUploadResponseDTO;
import com.example.fauna.model.enumeration.MediaPurpose;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

public interface ICloudService {

    List<MediaUploadResponseDTO> uploadFiles(List<MultipartFile> files, UUID userId, MediaPurpose purpose) throws IOException;

    void deleteFiles(List<UUID> mediaIds, UUID requesterUserId, boolean isAdmin);
}
