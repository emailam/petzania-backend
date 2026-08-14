package com.example.fauna._common.config;

import com.example.fauna.cloud.model.entity.Media;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.cloud.repository.MediaRepository;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.dto.user.UpdateUserProfileDTO;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.repository.UserRepository;
import com.example.fauna.user.service.contract.IUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static com.example.fauna._common.constant.CommonConstants.AUTHORIZATION_HEADER;
import static com.example.fauna._common.constant.CommonConstants.PETS_CACHE_NAME;
import static com.example.fauna._common.constant.CommonConstants.PETS_CACHE_TTL_SECONDS;
import static com.example.fauna._common.constant.CommonConstants.PRESENCE_USER_KEY_PREFIX;
import static com.example.fauna._common.constant.CommonConstants.USER_CORE_CACHE_NAME;
import static com.example.fauna._common.constant.CommonConstants.USER_CORE_CACHE_TTL_SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies the Redis-backed entity caches wired in {@link RedisCacheConfig}: the {@code pets}
 * and {@code userCore} caches (eviction + TTL), and that live presence is not cached.
 */
public class CacheEnhancementIntegrationTests extends IntegrationTestBase {

    @Autowired private IUserService userService;
    @Autowired private UserRepository userRepository;
    @Autowired private PetRepository petRepository;
    @Autowired private MediaRepository mediaRepository;

    private User userA;
    private User userB;
    private Pet pet;
    private String userAToken;
    private String userBToken;

    @BeforeEach
    void setUp() throws Exception {
        userA = userService.saveUser(TestDataUtil.createTestUser("cacheUserA"));
        userB = userService.saveUser(TestDataUtil.createTestUser("cacheUserB"));
        userAToken = obtainAccessToken(userA.getEmail(), DEFAULT_PASSWORD);
        userBToken = obtainAccessToken(userB.getEmail(), DEFAULT_PASSWORD);
        pet = petRepository.save(
                TestDataUtil.createTestPet(userA.getUserId(), "Fluffy", PetSpecies.DOG, Gender.MALE, 24));
    }

    // --- pets cache ---

    @Test
    void petCache_servesCachedValueThenEvictsOnPatch() throws Exception {
        mockMvc.perform(authorized(get("/api/pet/{id}", pet.getPetId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Fluffy"));

        mutatePetNameInDb("Changed in database");

        mockMvc.perform(authorized(get("/api/pet/{id}", pet.getPetId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Fluffy"));

        String update = objectMapper.writeValueAsString(java.util.Map.of("name", "NewName"));
        mockMvc.perform(authorized(patch("/api/pet/{id}", pet.getPetId()), userAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(update))
                .andExpect(status().isOk());

        mockMvc.perform(authorized(get("/api/pet/{id}", pet.getPetId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("NewName"));
    }

    @Test
    void petCache_evictedOnDelete() throws Exception {
        mockMvc.perform(authorized(get("/api/pet/{id}", pet.getPetId()), userAToken))
                .andExpect(status().isOk());

        mockMvc.perform(authorized(delete("/api/pet/{id}", pet.getPetId()), userAToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(authorized(get("/api/pet/{id}", pet.getPetId()), userAToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void petCache_ttlConfiguredOnRedis() throws Exception {
        mockMvc.perform(authorized(get("/api/pet/{id}", pet.getPetId()), userAToken))
                .andExpect(status().isOk());

        assertTtlWithin(PETS_CACHE_NAME, pet.getPetId(), PETS_CACHE_TTL_SECONDS);
    }

    @Test
    void petCache_roundTripsMediaIdsAndUrls() throws Exception {
        Media picture = mediaRepository.save(Media.builder()
                .userId(userA.getUserId())
                .key("pet_gallery/" + UUID.randomUUID() + ".jpg")
                .type("image/jpeg")
                .format("jpg")
                .purpose(MediaPurpose.PET_GALLERY)
                .fileSizeBytes(1024)
                .uploadedAt(Instant.now())
                .build());
        pet.setMyPicturesMediaIds(List.of(picture.getMediaId()));
        petRepository.saveAndFlush(pet);
        String expectedUrl = "https://cdn.test/" + picture.getKey();

        mockMvc.perform(authorized(get("/api/pet/{id}", pet.getPetId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myPicturesMediaIds[0]").value(picture.getMediaId().toString()))
                .andExpect(jsonPath("$.myPicturesURLs[0]").value(expectedUrl));

        jdbcTemplate.update("DELETE FROM pets_pictures_media_ids WHERE pet_id = ?", pet.getPetId());
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pets_pictures_media_ids WHERE pet_id = ?",
                Integer.class,
                pet.getPetId()));

        mockMvc.perform(authorized(get("/api/pet/{id}", pet.getPetId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myPicturesMediaIds[0]").value(picture.getMediaId().toString()))
                .andExpect(jsonPath("$.myPicturesURLs[0]").value(expectedUrl));
    }

    // --- userCore cache ---

    @Test
    void userCoreCache_servesCachedValueThenEvictsOnProfileUpdate() throws Exception {
        mockMvc.perform(authorized(get("/api/user/auth/{id}", userA.getUserId()), userBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bio").value("I love pets!"));

        mutateUserBioInDb("Changed in database");

        mockMvc.perform(authorized(get("/api/user/auth/{id}", userA.getUserId()), userBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bio").value("I love pets!"));

        UpdateUserProfileDTO update = new UpdateUserProfileDTO();
        update.setBio("Fresh bio");
        mockMvc.perform(authorized(patch("/api/user/auth/{id}", userA.getUserId()), userAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk());

        mockMvc.perform(authorized(get("/api/user/auth/{id}", userA.getUserId()), userBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bio").value("Fresh bio"));
    }

    @Test
    void userCoreCache_ttlConfiguredOnRedis() throws Exception {
        mockMvc.perform(authorized(get("/api/user/auth/{id}", userA.getUserId()), userBToken))
                .andExpect(status().isOk());

        assertTtlWithin(USER_CORE_CACHE_NAME, userA.getUserId(), USER_CORE_CACHE_TTL_SECONDS);
    }

    @Test
    void userCoreCache_onlineStatusReflectsLivePresence() throws Exception {
        redisTemplate.delete(PRESENCE_USER_KEY_PREFIX + userA.getUserId());

        mockMvc.perform(authorized(get("/api/user/auth/{id}", userA.getUserId()), userBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.online").value(false));

        redisTemplate.opsForValue().set(PRESENCE_USER_KEY_PREFIX + userA.getUserId(), "1");

        mockMvc.perform(authorized(get("/api/user/auth/{id}", userA.getUserId()), userBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.online").value(true));

        redisTemplate.delete(PRESENCE_USER_KEY_PREFIX + userA.getUserId());

        mockMvc.perform(authorized(get("/api/user/auth/{id}", userA.getUserId()), userBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.online").value(false));
    }

    // --- helpers ---

    private static MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request, String token) {
        return request.header(AUTHORIZATION_HEADER, token);
    }

    private void mutatePetNameInDb(String name) {
        Pet stored = petRepository.findById(pet.getPetId()).orElseThrow();
        stored.setName(name);
        petRepository.save(stored);
    }

    private void mutateUserBioInDb(String bio) {
        User stored = userRepository.findById(userA.getUserId()).orElseThrow();
        stored.setBio(bio);
        userRepository.save(stored);
    }

    private void assertTtlWithin(String cacheName, UUID id, int maxSeconds) {
        String key = findRedisCacheKey(cacheName, id);
        Long ttl = redisTemplate.getExpire(key);
        assertNotNull(ttl);
        assertTrue(ttl > 0, () -> "Expected redis TTL to be set for " + cacheName + " key " + key);
        assertTrue(ttl <= maxSeconds, () -> "Expected TTL <= " + maxSeconds + " but was " + ttl);
    }

    private String findRedisCacheKey(String cacheName, UUID id) {
        String idValue = id.toString();
        for (String candidate : new String[] {idValue, cacheName + "::" + idValue, cacheName + ":" + idValue}) {
            Long ttl = redisTemplate.getExpire(candidate);
            if (ttl != null && ttl > 0) {
                return candidate;
            }
        }

        var keys = redisTemplate.keys("*" + idValue + "*");
        assertNotNull(keys);
        return keys.stream()
                .filter(key -> key.contains(idValue))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "No redis cache key found for cache=" + cacheName + " id=" + idValue + " keys=" + keys));
    }
}
