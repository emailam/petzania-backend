package com.example.fauna.cloud.controller;

import com.example.fauna.cloud.model.entity.Media;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.cloud.model.exception.MediaNotFound;
import com.example.fauna.cloud.repository.MediaRepository;
import com.example.fauna.cloud.service.impl.MediaService;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.repository.UserRepository;
import com.example.fauna.user.service.contract.IUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CloudControllerIntegrationTests extends IntegrationTestBase {

    private static final byte[] JPEG_HEADER = new byte[]{
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 0x4A, 0x46
    };

    @Autowired
    private IUserService userService;

    @Autowired
    private MediaRepository mediaRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private MediaService mediaService;

    private User owner;
    private User otherUser;
    private String ownerToken;
    private String otherToken;
    private String adminToken;

    @BeforeEach
    void setUpUsers() throws Exception {
        owner = userService.saveUser(TestDataUtil.createTestUser("cloudOwner"));
        otherUser = userService.saveUser(TestDataUtil.createTestUser("cloudOther"));
        ownerToken = obtainAccessToken(owner.getEmail(), DEFAULT_PASSWORD);
        otherToken = obtainAccessToken(otherUser.getEmail(), DEFAULT_PASSWORD);

        var admin = TestDataUtil.createAdmin("cloudAdmin");
        admin.setPassword(new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(12).encode(DEFAULT_PASSWORD));
        jdbcTemplate.update(
                "INSERT INTO admins (admin_id, username, password, role) VALUES (?, ?, ?, ?)",
                UUID.randomUUID(), admin.getUsername(), admin.getPassword(), admin.getRole().name());
        adminToken = obtainAdminToken(admin.getUsername(), DEFAULT_PASSWORD);
    }

    @Test
    void uploadFiles_returnsMediaIdAndUrl() throws Exception {
        mockMvc.perform(uploadMultipart("photo.jpg", "image/jpeg", JPEG_HEADER, MediaPurpose.PET_GALLERY)
                        .header("Authorization", ownerToken))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$[0].mediaId").exists())
                .andExpect(MockMvcResultMatchers.jsonPath("$[0].url").exists());
    }

    @Test
    void uploadFiles_returnsSignedUrlOnlyForChatAttachments() throws Exception {
        mockMvc.perform(uploadMultipart("private.jpg", "image/jpeg", JPEG_HEADER, MediaPurpose.CHAT_ATTACHMENT)
                        .header("Authorization", ownerToken))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$[0].url",
                        startsWith("https://signed.test/chat_attachment/")))
                .andExpect(MockMvcResultMatchers.jsonPath("$[0].url",
                        endsWith(".jpg?signature=test")));

        mockMvc.perform(uploadMultipart("public.jpg", "image/jpeg", JPEG_HEADER, MediaPurpose.PET_GALLERY)
                        .header("Authorization", ownerToken))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$[0].url",
                        startsWith("https://cdn.test/pet_gallery/")));
    }

    @Test
    void uploadFiles_trustsDeclaredContentTypeForStaging() throws Exception {
        mockMvc.perform(uploadMultipart("photo.jpg", "image/jpeg", "not-an-image".getBytes(), MediaPurpose.PET_GALLERY)
                        .header("Authorization", ownerToken))
                .andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    void uploadFiles_rejectsWrongTypeForPurpose() throws Exception {
        byte[] pdfHeader = new byte[]{0x25, 0x50, 0x44, 0x46, 0x2D, 0x31, 0x2E, 0x34};
        mockMvc.perform(uploadMultipart("doc.pdf", "application/pdf", pdfHeader, MediaPurpose.PROFILE_PICTURE)
                        .header("Authorization", ownerToken))
                .andExpect(MockMvcResultMatchers.status().isBadRequest());
    }

    @Test
    void uploadFiles_skipsEmptyFiles() throws Exception {
        MockMultipartFile empty = new MockMultipartFile(
                "files", "empty.jpg", "image/jpeg", new byte[0]);
        mockMvc.perform(MockMvcRequestBuilders.multipart("/api/cloud/files")
                        .file(empty)
                        .file(new MockMultipartFile("files", "photo.jpg", "image/jpeg", JPEG_HEADER))
                        .param("purpose", MediaPurpose.PET_GALLERY.name())
                        .header("Authorization", ownerToken))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.length()").value(1));
    }

    @Test
    void deleteFiles_ownerCanDeleteOwnMedia() throws Exception {
        Media media = mediaRepository.save(createMedia(owner.getUserId(), MediaPurpose.PET_GALLERY));

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/cloud/files")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(media.getMediaId())))
                        .header("Authorization", ownerToken))
                .andExpect(MockMvcResultMatchers.status().isNoContent());

        assertTrue(mediaRepository.findById(media.getMediaId()).isEmpty());
    }

    @Test
    void deleteFiles_otherUserCannotDelete() throws Exception {
        Media media = mediaRepository.save(createMedia(owner.getUserId(), MediaPurpose.PET_GALLERY));

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/cloud/files")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(media.getMediaId())))
                        .header("Authorization", otherToken))
                .andExpect(MockMvcResultMatchers.status().isForbidden());

        assertTrue(mediaRepository.findById(media.getMediaId()).isPresent());
    }

    @Test
    void deleteFiles_adminCanDeleteAnyMedia() throws Exception {
        Media media = mediaRepository.save(createMedia(owner.getUserId(), MediaPurpose.PET_GALLERY));

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/cloud/files")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(media.getMediaId())))
                        .header("Authorization", adminToken))
                .andExpect(MockMvcResultMatchers.status().isNoContent());

        assertTrue(mediaRepository.findById(media.getMediaId()).isEmpty());
    }

    @Test
    void deleteFiles_notFound_returns404() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.delete("/api/cloud/files")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(UUID.randomUUID())))
                        .header("Authorization", ownerToken))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
    }

    @Test
    void uploadFiles_requiresAuthentication() throws Exception {
        mockMvc.perform(uploadMultipart("photo.jpg", "image/jpeg", JPEG_HEADER, MediaPurpose.PET_GALLERY))
                .andExpect(MockMvcResultMatchers.status().isUnauthorized());
    }

    @Test
    void deleteFiles_stillReferencedByProfile_returnsBadRequest() throws Exception {
        Media media = mediaRepository.save(createMedia(owner.getUserId(), MediaPurpose.PROFILE_PICTURE));
        owner.setProfilePictureMediaId(media.getMediaId());
        userRepository.save(owner);

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/cloud/files")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(media.getMediaId())))
                        .header("Authorization", ownerToken))
                .andExpect(MockMvcResultMatchers.status().isBadRequest());

        assertTrue(mediaRepository.findById(media.getMediaId()).isPresent());
        assertEquals(media.getMediaId(),
                userRepository.findById(owner.getUserId()).orElseThrow().getProfilePictureMediaId());
    }

    @Test
    void assertMediaForPurpose_softDeletedMedia_throwsNotFound() {
        Media media = mediaRepository.save(createMedia(owner.getUserId(), MediaPurpose.PET_GALLERY));
        mediaRepository.delete(media);

        assertThrows(MediaNotFound.class, () ->
                mediaService.assertMediaForPurpose(
                        List.of(media.getMediaId()), MediaPurpose.PET_GALLERY, owner.getUserId()));
    }

    private static Media createMedia(UUID userId, MediaPurpose purpose) {
        return Media.builder()
                .userId(userId)
                .key("image/" + UUID.randomUUID() + "-photo.jpg")
                .type("image/jpeg")
                .format("jpg")
                .purpose(purpose)
                .fileSizeBytes(1024L)
                .uploadedAt(Instant.now())
                .build();
    }

    private static MockHttpServletRequestBuilder uploadMultipart(
            String filename, String contentType, byte[] content, MediaPurpose purpose) {
        return MockMvcRequestBuilders.multipart("/api/cloud/files")
                .file(new MockMultipartFile("files", filename, contentType, content))
                .param("purpose", purpose.name());
    }
}
