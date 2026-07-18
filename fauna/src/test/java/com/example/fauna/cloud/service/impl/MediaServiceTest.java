package com.example.fauna.cloud.service.impl;

import com.example.fauna.cloud.model.exception.InvalidMediaFile;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class MediaServiceTest {

    private final MediaService mediaService = new MediaService(null, null, null, null, null, null);

    private static final byte[] JPEG_HEADER = new byte[]{
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 0x4A, 0x46
    };

    private static final byte[] PNG_HEADER = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00
    };

    private static final byte[] PDF_HEADER = new byte[]{
            0x25, 0x50, 0x44, 0x46, 0x2D, 0x31, 0x2E, 0x34
    };

    @Test
    void validateUpload_acceptsJpegForPetGallery() throws IOException {
        MockMultipartFile file = new MockMultipartFile(
                "files", "photo.jpg", "image/jpeg", JPEG_HEADER);
        assertEquals("image/jpeg", mediaService.validateUpload(file, MediaPurpose.PET_GALLERY));
    }

    @Test
    void validateUpload_rejectsPdfForProfilePicture() {
        MockMultipartFile file = new MockMultipartFile(
                "files", "doc.pdf", "application/pdf", PDF_HEADER);
        assertThrows(InvalidMediaFile.class,
                () -> mediaService.validateUpload(file, MediaPurpose.PROFILE_PICTURE));
    }

    @Test
    void validateUpload_rejectsContentTypeMismatch() {
        MockMultipartFile file = new MockMultipartFile(
                "files", "photo.jpg", "image/png", JPEG_HEADER);
        assertThrows(InvalidMediaFile.class,
                () -> mediaService.validateUpload(file, MediaPurpose.PET_GALLERY));
    }

    @Test
    void validateUpload_rejectsExecutableSignature() {
        byte[] exeHeader = new byte[]{0x4D, 0x5A, 0x00, 0x00};
        MockMultipartFile file = new MockMultipartFile(
                "files", "photo.jpg", "image/jpeg", exeHeader);
        assertThrows(InvalidMediaFile.class,
                () -> mediaService.validateUpload(file, MediaPurpose.PET_GALLERY));
    }

    @Test
    void validateUpload_rejectsBlockedExtension() {
        MockMultipartFile file = new MockMultipartFile(
                "files", "photo.exe.jpg", "image/jpeg", JPEG_HEADER);
        assertThrows(InvalidMediaFile.class,
                () -> mediaService.validateUpload(file, MediaPurpose.PET_GALLERY));
    }

    @Test
    void validateUpload_acceptsMp4ForPetGallery() throws IOException {
        byte[] mp4Header = new byte[]{
                0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70, 0x69, 0x73, 0x6F, 0x6D
        };
        MockMultipartFile file = new MockMultipartFile(
                "files", "clip.mp4", "video/mp4", mp4Header);
        assertEquals("video/mp4", mediaService.validateUpload(file, MediaPurpose.PET_GALLERY));
    }

    @Test
    void validateUpload_acceptsMp4ForChatAttachment() throws IOException {
        byte[] mp4Header = new byte[]{
                0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70, 0x69, 0x73, 0x6F, 0x6D
        };
        MockMultipartFile file = new MockMultipartFile(
                "files", "clip.mp4", "video/mp4", mp4Header);
        assertEquals("video/mp4", mediaService.validateUpload(file, MediaPurpose.CHAT_ATTACHMENT));
    }

    @Test
    void detectContentType_identifiesPngAndPdf() {
        assertEquals("image/png", MediaService.detectContentType(PNG_HEADER));
        assertEquals("application/pdf", MediaService.detectContentType(PDF_HEADER));
    }
}
