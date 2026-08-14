package com.example.fauna.cloud.service.impl;

import com.example.fauna.cloud.model.exception.InvalidMediaFile;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MediaServiceTest {

    private final MediaService mediaService = new MediaService(null, null, null, null, null, null);

    @Test
    void assertContentTypeAllowed_acceptsSupportedTypeForPurpose() {
        assertDoesNotThrow(() ->
                mediaService.assertContentTypeAllowed(MediaPurpose.PET_GALLERY, "image/jpeg"));
    }

    @Test
    void assertContentTypeAllowed_rejectsUnsupportedTypeForPurpose() {
        assertThrows(InvalidMediaFile.class,
                () -> mediaService.assertContentTypeAllowed(MediaPurpose.PROFILE_PICTURE, "application/pdf"));
    }

    @Test
    void assertContentTypeAllowed_rejectsMissingContentType() {
        assertThrows(InvalidMediaFile.class,
                () -> mediaService.assertContentTypeAllowed(MediaPurpose.PET_GALLERY, null));
    }

    @Test
    void assertContentTypeAllowed_rejectsVideoForPetGallery() {
        assertThrows(InvalidMediaFile.class,
                () -> mediaService.assertContentTypeAllowed(MediaPurpose.PET_GALLERY, "video/mp4"));
    }

    @Test
    void assertContentTypeAllowed_acceptsVideoForChatAttachment() {
        assertDoesNotThrow(() ->
                mediaService.assertContentTypeAllowed(MediaPurpose.CHAT_ATTACHMENT, "video/mp4"));
    }
}
