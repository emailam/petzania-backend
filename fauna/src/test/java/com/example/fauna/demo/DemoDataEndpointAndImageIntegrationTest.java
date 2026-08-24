package com.example.fauna.demo;

import com.amazonaws.AmazonClientException;
import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.example.fauna.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.InputStream;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DemoDataEndpointAndImageIntegrationTest extends IntegrationTestBase {

    private static final String SEED_ENDPOINT = "/api/demo/seed";
    private static final int FAILURE_ON_UPLOAD = 6;

    @Autowired private DemoDataSeedService seedService;
    @Autowired private DemoDataImageService imageService;
    @Autowired private AmazonS3 amazonS3;

    @Test
    void seedEndpoint_allowsOnlySuperAdmin() throws Exception {
        clearInvocations(amazonS3);

        mockMvc.perform(post(SEED_ENDPOINT))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post(SEED_ENDPOINT).with(user("demo-user").roles("USER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post(SEED_ENDPOINT).with(user("demo-admin").roles("ADMIN")))
                .andExpect(status().isForbidden());

        assertThat(tableCount("users")).isZero();
        assertThat(tableCount("media")).isZero();
        verifyNoInteractions(amazonS3);
    }

    @Test
    void imageFailure_keepsCompletedAttachments_thenSuperAdminEndpointResumesAndIsIdempotent() throws Exception {
        clearInvocations(amazonS3);
        assertThat(mockingDetails(amazonS3).isMock()).isTrue();
        DemoDataSeedService.SeedSummary coreSummary = seedService.seed();
        assertThat(coreSummary.skipped()).isFalse();

        AtomicInteger uploadAttempts = new AtomicInteger();
        doAnswer(invocation -> {
            if (uploadAttempts.incrementAndGet() == FAILURE_ON_UPLOAD) {
                throw new AmazonClientException("simulated demo image upload failure");
            }
            return null;
        }).when(amazonS3).putObject(anyString(), anyString(), any(InputStream.class), any(ObjectMetadata.class));

        assertThatThrownBy(imageService::seedMissingImages)
                .isInstanceOf(AmazonClientException.class)
                .hasMessage("simulated demo image upload failure");

        assertThat(countDemoProfilesWithPictures()).isEqualTo(2);
        assertThat(tableCount("pets_pictures_media_ids")).isEqualTo(3);
        assertThat(tableCount("media")).isEqualTo(5);
        assertThat(tableCount("users")).isEqualTo(40);
        assertThat(tableCount("pets")).isEqualTo(80);
        assertThat(queryCount("SELECT COUNT(*) FROM app_config WHERE config_key='demo-data.images.v1'"))
                .isZero();
        verify(amazonS3, times(FAILURE_ON_UPLOAD)).putObject(
                eq("petzania-media-test"), anyString(), any(InputStream.class),
                argThat(metadata -> "image/jpeg".equals(metadata.getContentType())
                        && metadata.getContentLength() > 0));

        clearInvocations(amazonS3);
        mockMvc.perform(post(SEED_ENDPOINT).with(user("demo-super-admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dataSkipped").value(true))
                .andExpect(jsonPath("$.profilePicturesAdded").value(38))
                .andExpect(jsonPath("$.petPicturesAdded").value(77))
                .andExpect(jsonPath("$.counts.users").value(40))
                .andExpect(jsonPath("$.counts.pets").value(80))
                .andExpect(jsonPath("$.counts.messages").value(250));

        verify(amazonS3, times(115)).putObject(
                eq("petzania-media-test"), anyString(), any(InputStream.class),
                argThat(metadata -> "image/jpeg".equals(metadata.getContentType())
                        && metadata.getContentLength() > 0));
        assertCompleteImageGraph();

        clearInvocations(amazonS3);
        mockMvc.perform(post(SEED_ENDPOINT).with(user("demo-super-admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dataSkipped").value(true))
                .andExpect(jsonPath("$.profilePicturesAdded").value(0))
                .andExpect(jsonPath("$.petPicturesAdded").value(0))
                .andExpect(jsonPath("$.counts.users").value(40))
                .andExpect(jsonPath("$.counts.pets").value(80))
                .andExpect(jsonPath("$.counts.messages").value(250));

        assertCompleteImageGraph();
        verifyNoInteractions(amazonS3);
    }

    private void assertCompleteImageGraph() {
        assertThat(countDemoProfilesWithPictures()).isEqualTo(40);
        assertThat(queryCount("""
                SELECT COUNT(*) FROM (
                    SELECT p.pet_id
                    FROM pets p
                    LEFT JOIN pets_pictures_media_ids picture ON picture.pet_id=p.pet_id
                    WHERE p.deleted_at IS NULL
                    GROUP BY p.pet_id
                    HAVING COUNT(picture.picture_media_id) <> 1
                ) invalid_pet
                """)).isZero();
        assertThat(tableCount("pets_pictures_media_ids")).isEqualTo(80);
        assertThat(tableCount("media")).isEqualTo(120);

        assertThat(queryCount("""
                SELECT COUNT(*) FROM users u
                JOIN media m ON m.media_id=u.profile_picture_media_id
                WHERE u.email LIKE '%@demo.petzania.invalid'
                  AND u.deleted_at IS NULL AND m.deleted_at IS NULL
                  AND m.user_id=u.user_id AND m.purpose='PROFILE_PICTURE'
                  AND m.type='image/jpeg' AND m.format='jpg'
                  AND m.media_key='profile_picture/' || m.media_id || '.jpg'
                  AND m.file_size_bytes > 0 AND m.uploaded_at IS NOT NULL
                """)).isEqualTo(40);
        assertThat(queryCount("""
                SELECT COUNT(*) FROM pets p
                JOIN pets_pictures_media_ids picture ON picture.pet_id=p.pet_id
                JOIN media m ON m.media_id=picture.picture_media_id
                WHERE p.deleted_at IS NULL AND m.deleted_at IS NULL
                  AND m.user_id=p.user_id AND m.purpose='PET_GALLERY'
                  AND m.type='image/jpeg' AND m.format='jpg'
                  AND m.media_key='pet_gallery/' || m.media_id || '.jpg'
                  AND m.file_size_bytes > 0 AND m.uploaded_at IS NOT NULL
                """)).isEqualTo(80);
        assertThat(queryCount("SELECT COUNT(DISTINCT media_key) FROM media")).isEqualTo(120);
        assertThat(queryCount("SELECT COUNT(*) FROM app_config WHERE config_key='demo-data.images.v1'"))
                .isEqualTo(1);
    }

    private long countDemoProfilesWithPictures() {
        return queryCount("""
                SELECT COUNT(*) FROM users
                WHERE email LIKE '%@demo.petzania.invalid'
                  AND deleted_at IS NULL AND profile_picture_media_id IS NOT NULL
                """);
    }

    private long tableCount(String table) {
        return queryCount("SELECT COUNT(*) FROM " + table);
    }

    private long queryCount(String sql) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class);
        return value == null ? 0 : value;
    }
}
