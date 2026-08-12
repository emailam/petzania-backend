package com.example.fauna.cloud.controller;

import com.example.fauna._common.util.SecurityUtils;
import com.example.fauna.cloud.service.contract.ICloudService;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.cloud.model.dto.MediaUploadResponseDTO;
import com.example.fauna._common.annotation.RateLimit;
import com.example.fauna.user.model.misc.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.AllArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@AllArgsConstructor
@RestController
@RequestMapping("/api/cloud")
@Tag(name = "Cloud", description = "Endpoints for cloud management")
public class CloudController {
    private ICloudService cloudService;

    @Operation(summary = "Upload one or more files to cloud storage")
    @PostMapping(path = "/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RateLimit
    public ResponseEntity<List<MediaUploadResponseDTO>> uploadFiles(
            @RequestPart(name = "files") List<MultipartFile> files,
            @RequestParam(name = "purpose") MediaPurpose purpose) throws IOException {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        return ResponseEntity.ok(cloudService.uploadFiles(files, userPrincipal.getUserId(), purpose));
    }

    @Operation(summary = "Delete one or more files from cloud storage")
    @DeleteMapping("/files")
    @RateLimit
    public ResponseEntity<Void> deleteFiles(@RequestBody List<UUID> mediaIds) {
        boolean isAdmin = SecurityUtils.isAdminActor();
        UUID requesterUserId = null;
        if (!isAdmin) {
            requesterUserId = SecurityUtils.getCurrentUser().getUserId();
        }
        cloudService.deleteFiles(mediaIds, requesterUserId, isAdmin);
        return ResponseEntity.noContent().build();
    }
}
