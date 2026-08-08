package com.example.fauna.cloud.service.impl;

import com.amazonaws.services.s3.AmazonS3;
import com.example.fauna.cloud.config.CloudStorageConfig;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.cloud.repository.MediaRepository;
import com.example.fauna.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * CloudService is {@code !dev}-only; tests use NoopCloudService. This constructs the real
 * upload path with a mocked S3 client and a Spring transaction so DB rollback can be asserted.
 */
class CloudServiceUploadRollbackIntegrationTest extends IntegrationTestBase {

    private static final byte[] JPEG_HEADER = new byte[]{
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 0x4A, 0x46
    };

    @Autowired private MediaRepository mediaRepository;
    @Autowired private MediaService mediaService;
    @Autowired private PlatformTransactionManager transactionManager;

    @Test
    void uploadFiles_s3PutFails_rollsBackMediaRow() {
        AmazonS3 s3Client = mock(AmazonS3.class);
        when(s3Client.putObject(anyString(), anyString(), any(), any()))
                .thenThrow(new RuntimeException("s3 down"));

        CloudStorageConfig config = new CloudStorageConfig();
        config.setBucketName("bucket");
        config.setMaxSize(Map.of(
                "image", 10_000_000L,
                "video", 50_000_000L,
                "application-pdf", 10_000_000L));

        CloudService cloudService = new CloudService(mediaRepository, s3Client, config, mediaService);
        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        MockMultipartFile file = new MockMultipartFile("files", "photo.jpg", "image/jpeg", JPEG_HEADER);

        assertThrows(RuntimeException.class, () -> tx.executeWithoutResult(status -> {
            try {
                cloudService.uploadFiles(List.of(file), UUID.randomUUID(), MediaPurpose.PET_GALLERY);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }));

        assertEquals(0, mediaRepository.count());
        assertEquals(0, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM media", Integer.class));
    }
}
