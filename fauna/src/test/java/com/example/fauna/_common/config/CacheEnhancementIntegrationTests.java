package com.example.fauna._common.config;

import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.model.enums.NotificationStatus;
import com.example.fauna.notification.model.enums.NotificationType;
import com.example.fauna.notification.repository.NotificationRepository;
import com.example.fauna.notification.service.impl.NotificationUnreadCounterService;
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
import java.util.UUID;

import static com.example.fauna._common.constant.CommonConstants.AUTHORIZATION_HEADER;
import static com.example.fauna._common.constant.CommonConstants.PETS_CACHE_NAME;
import static com.example.fauna._common.constant.CommonConstants.PETS_CACHE_TTL_SECONDS;
import static com.example.fauna._common.constant.CommonConstants.PRESENCE_USER_KEY_PREFIX;
import static com.example.fauna._common.constant.CommonConstants.USER_CORE_CACHE_NAME;
import static com.example.fauna._common.constant.CommonConstants.USER_CORE_CACHE_TTL_SECONDS;
import static com.example.fauna.notification.constant.NotificationConstants.NOTIF_UNREAD_KEY_PREFIX;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies the Redis-backed entity caches wired in {@link RedisCacheConfig}: the {@code pets}
 * and {@code userCore} caches (eviction + TTL), that live presence is not cached, and that the
 * notification unread counter rebuilds from the database.
 */
public class CacheEnhancementIntegrationTests extends IntegrationTestBase {

    @Autowired private NotificationUnreadCounterService unreadCounter;
    @Autowired private IUserService userService;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PetRepository petRepository;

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

    // --- notification unread counter ---

    @Test
    void unreadCounter_rebuildsFromDbAfterRedisFlush() {
        notificationRepository.save(TestDataUtil.createTestNotification(
                userA.getUserId(), NotificationType.NEW_FOLLOWER, "n1", NotificationStatus.UNREAD, Instant.now()));
        notificationRepository.save(TestDataUtil.createTestNotification(
                userA.getUserId(), NotificationType.PET_PARTNER_MATCH, "n2", NotificationStatus.UNREAD, Instant.now()));

        assertEquals(2, unreadCounter.getCount(userA.getUserId()));
        redisTemplate.delete(NOTIF_UNREAD_KEY_PREFIX + userA.getUserId());
        assertEquals(2, unreadCounter.getCount(userA.getUserId()));
    }

    @Test
    void unreadCounter_decrementsOnMarkRead() throws Exception {
        Notification notification = notificationRepository.save(TestDataUtil.createTestNotification(
                userA.getUserId(), NotificationType.NEW_FOLLOWER, "n1", NotificationStatus.UNREAD, Instant.now()));
        unreadCounter.getCount(userA.getUserId());

        mockMvc.perform(authorized(put("/api/notifications/mark-read/{id}", notification.getNotificationId()), userAToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());

        assertEquals(0, unreadCounter.getCount(userA.getUserId()));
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
