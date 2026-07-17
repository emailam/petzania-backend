package com.example.fauna._cloud.service.contract;

import com.example.fauna._cloud.model.enums.MediaPurpose;
import com.example.fauna._cloud.model.dto.MediaUploadResponseDTO;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

public interface ICloudService {

    List<MediaUploadResponseDTO> uploadFiles(List<MultipartFile> files, UUID userId, MediaPurpose purpose) throws IOException;

    void deleteFiles(List<UUID> mediaIds, UUID requesterUserId, boolean isAdmin);
}
