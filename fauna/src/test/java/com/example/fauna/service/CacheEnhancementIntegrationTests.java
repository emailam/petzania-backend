package com.example.fauna.service;

import com.example.fauna.TestDataUtil;
import com.example.fauna.model.dto.pet.UpdatePetDTO;
import com.example.fauna.model.dto.petpost.UpdatePetPostDTO;
import com.example.fauna.model.dto.email.EmailDTO;
import com.example.fauna.model.dto.user.UpdateUserProfileDto;
import com.example.fauna.model.entity.adoption_and_breeding.PetPost;
import com.example.fauna.model.entity.notification.Notification;
import com.example.fauna.model.entity.user_management.Pet;
import com.example.fauna.model.entity.user_management.User;
import com.example.fauna.model.enumeration.NotificationStatus;
import com.example.fauna.model.enumeration.NotificationType;
import com.example.fauna.model.enumeration.PetPostStatus;
import com.example.fauna.model.enumeration.PetPostType;
import com.example.fauna.repository.adoption_and_breeding.PetPostRepository;
import com.example.fauna.repository.notification.NotificationRepository;
import com.example.fauna.repository.user_management.PetRepository;
import com.example.fauna.repository.user_management.UserRepository;
import com.example.fauna.service._impl.notification.NotificationUnreadCounterService;
import com.example.fauna.service.user_management.IUserService;
import com.example.fauna.support.IntegrationTestBase;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.UUID;

import static com.example.fauna.constant.Constants.AUTHORIZATION_HEADER;
import static com.example.fauna.constant.Constants.NOTIF_UNREAD_KEY_PREFIX;
import static com.example.fauna.constant.Constants.PET_POSTS_CACHE_NAME;
import static com.example.fauna.constant.Constants.PET_POSTS_CACHE_TTL_SECONDS;
import static com.example.fauna.constant.Constants.PETS_CACHE_NAME;
import static com.example.fauna.constant.Constants.PETS_CACHE_TTL_SECONDS;
import static com.example.fauna.constant.Constants.PRESENCE_TOUCH_KEY_PREFIX;
import static com.example.fauna.constant.Constants.PRESENCE_USER_KEY_PREFIX;
import static com.example.fauna.constant.Constants.USER_CORE_CACHE_NAME;
import static com.example.fauna.constant.Constants.USER_CORE_CACHE_TTL_SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Transactional
public class CacheEnhancementIntegrationTests extends IntegrationTestBase {

    @Autowired private NotificationUnreadCounterService unreadCounter;
    @Autowired private IUserService userService;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PetRepository petRepository;
    @Autowired private PetPostRepository petPostRepository;
    @Autowired private EntityManager entityManager;

    private User userA;
    private User userB;
    private Pet pet;
    private PetPost post;
    private String userAToken;
    private String userBToken;

    @BeforeEach
    void setUp() throws Exception {
        userA = userService.saveUser(TestDataUtil.createTestUser("cacheUserA"));
        userB = userService.saveUser(TestDataUtil.createTestUser("cacheUserB"));
        userAToken = obtainAccessToken(userA.getEmail(), DEFAULT_PASSWORD);
        userBToken = obtainAccessToken(userB.getEmail(), DEFAULT_PASSWORD);
        pet = petRepository.save(TestDataUtil.createTestPet(userA));
        post = petPostRepository.save(PetPost.builder()
                .owner(userA)
                .pet(pet)
                .postType(PetPostType.BREEDING)
                .postStatus(PetPostStatus.PENDING)
                .description("Cache test post")
                .latitude(0.0)
                .longitude(0.0)
                .reacts(0)
                .reactedUsers(new HashSet<>())
                .build());
    }

    @Test
    void cachedPetAndPetPost_deserializeCorrectlyAfterCacheHit() throws Exception {
        mockMvc.perform(authorized(get("/api/pet/{id}", pet.getPetId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dateOfBirth").exists());

        mockMvc.perform(authorized(get("/api/pet/{id}", pet.getPetId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dateOfBirth").isNotEmpty())
                .andExpect(jsonPath("$.name").value("Fluffy"));

        mockMvc.perform(authorized(get("/api/pet-posts/{id}", post.getPostId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.petDTO.dateOfBirth").exists());

        mockMvc.perform(authorized(get("/api/pet-posts/{id}", post.getPostId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.petDTO.dateOfBirth").isNotEmpty())
                .andExpect(jsonPath("$.description").value("Cache test post"));
    }

    @Test
    void petPostCache_notEvictedOnUpdate() throws Exception {
        warmPetPostCache();

        UpdatePetPostDTO update = new UpdatePetPostDTO();
        update.setDescription("Updated in database");
        mockMvc.perform(authorized(patch("/api/pet-posts/{id}", post.getPostId()), userAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Updated in database"));

        mockMvc.perform(authorized(get("/api/pet-posts/{id}", post.getPostId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Cache test post"));

        assertEquals("Updated in database", petPostRepository.findById(post.getPostId()).orElseThrow().getDescription());
    }

    @Test
    void petPostCache_notEvictedOnDelete() throws Exception {
        warmPetPostCache();

        mockMvc.perform(authorized(delete("/api/pet-posts/{id}", post.getPostId()), userAToken))
                .andExpect(status().isNoContent());

        assertFalse(petPostRepository.existsById(post.getPostId()));

        mockMvc.perform(authorized(get("/api/pet-posts/{id}", post.getPostId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Cache test post"));
    }

    @Test
    void petPostCache_notEvictedOnInterest() throws Exception {
        warmPetPostCache();
        mutatePostDescriptionInDb("Changed directly in database");

        mockMvc.perform(authorized(put("/api/pet-posts/{id}/interested", post.getPostId()), userBToken))
                .andExpect(status().isOk());

        mockMvc.perform(authorized(get("/api/pet-posts/{id}", post.getPostId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Cache test post"));

        assertEquals("Changed directly in database", petPostRepository.findById(post.getPostId()).orElseThrow().getDescription());
    }

    @Test
    void petPostCache_evictedOnReact() throws Exception {
        mockMvc.perform(authorized(get("/api/pet-posts/{id}", post.getPostId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reacts").value(0))
                .andExpect(jsonPath("$.description").value("Cache test post"));

        mutatePostDescriptionInDb("Changed in database");

        mockMvc.perform(authorized(get("/api/pet-posts/{id}", post.getPostId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reacts").value(0))
                .andExpect(jsonPath("$.description").value("Cache test post"));

        mockMvc.perform(authorized(put("/api/pet-posts/{id}/react", post.getPostId()), userBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reacts").value(1));

        mockMvc.perform(authorized(get("/api/pet-posts/{id}", post.getPostId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reacts").value(1))
                .andExpect(jsonPath("$.description").value("Changed in database"));
    }

    @Test
    void petPostCache_ttlConfiguredAndExpiresToServeFreshData() throws Exception {
        warmPetPostCache();
        assertTtlWithin(PET_POSTS_CACHE_NAME, post.getPostId(), PET_POSTS_CACHE_TTL_SECONDS);

        mutatePostDescriptionInDb("Fresh after TTL");

        mockMvc.perform(authorized(get("/api/pet-posts/{id}", post.getPostId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Cache test post"));

        forceCacheExpiry(PET_POSTS_CACHE_NAME, post.getPostId());

        mockMvc.perform(authorized(get("/api/pet-posts/{id}", post.getPostId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Fresh after TTL"));
    }

    @Test
    void petCache_evictedOnPatch() throws Exception {
        mockMvc.perform(authorized(get("/api/pet/{id}", pet.getPetId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Fluffy"));

        pet.setName("Changed in database");
        petRepository.save(pet);

        mockMvc.perform(authorized(get("/api/pet/{id}", pet.getPetId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Fluffy"));

        UpdatePetDTO update = new UpdatePetDTO();
        update.setName("NewName");
        mockMvc.perform(authorized(patch("/api/pet/{id}", pet.getPetId()), userAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk());

        mockMvc.perform(authorized(get("/api/pet/{id}", pet.getPetId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("NewName"));
    }

    @Test
    void petCache_evictedOnDelete() throws Exception {
        Pet deletablePet = petRepository.save(TestDataUtil.createTestPet(userA));

        mockMvc.perform(authorized(get("/api/pet/{id}", deletablePet.getPetId()), userAToken))
                .andExpect(status().isOk());

        mockMvc.perform(authorized(delete("/api/pet/{id}", deletablePet.getPetId()), userAToken))
                .andExpect(status().isNoContent());

        entityManager.flush();
        entityManager.clear();
        assertFalse(petRepository.existsById(deletablePet.getPetId()));

        mockMvc.perform(authorized(get("/api/pet/{id}", deletablePet.getPetId()), userAToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void petCache_ttlConfiguredOnRedis() throws Exception {
        mockMvc.perform(authorized(get("/api/pet/{id}", pet.getPetId()), userAToken))
                .andExpect(status().isOk());

        assertTtlWithin(PETS_CACHE_NAME, pet.getPetId(), PETS_CACHE_TTL_SECONDS);
    }

    @Test
    void userCoreCache_evictedOnProfileUpdate() throws Exception {
        warmUserProfileCache();

        userA.setBio("Changed in database");
        userRepository.save(userA);

        mockMvc.perform(authorized(get("/api/user/auth/{id}", userA.getUserId()), userBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bio").value("I love pets!"));

        UpdateUserProfileDto update = new UpdateUserProfileDto();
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
    void userCoreCache_evictedOnDelete() throws Exception {
        User deletableUser = userService.saveUser(TestDataUtil.createTestUser("cacheUserDelete"));

        mockMvc.perform(authorized(get("/api/user/auth/{id}", deletableUser.getUserId()), userBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bio").value("I love pets!"));

        EmailDTO emailDTO = new EmailDTO();
        emailDTO.setEmail(deletableUser.getEmail());
        userService.deleteUser(emailDTO);
        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(authorized(get("/api/user/auth/{id}", deletableUser.getUserId()), userBToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void userCoreCache_ttlConfiguredAndExpiresToServeFreshData() throws Exception {
        warmUserProfileCache();
        assertTtlWithin(USER_CORE_CACHE_NAME, userA.getUserId(), USER_CORE_CACHE_TTL_SECONDS);

        userA.setBio("Fresh after TTL");
        userRepository.save(userA);

        mockMvc.perform(authorized(get("/api/user/auth/{id}", userA.getUserId()), userBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bio").value("I love pets!"));

        forceCacheExpiry(USER_CORE_CACHE_NAME, userA.getUserId());

        mockMvc.perform(authorized(get("/api/user/auth/{id}", userA.getUserId()), userBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bio").value("Fresh after TTL"));
    }

    @Test
    void userCoreCache_onlineStatusReflectsLivePresence() throws Exception {
        warmUserProfileCache();
        redisTemplate.delete(PRESENCE_USER_KEY_PREFIX + userA.getUserId());
        redisTemplate.delete(PRESENCE_TOUCH_KEY_PREFIX + userA.getUserId());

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

    @Test
    void unreadCounter_rebuildsFromDbAfterRedisFlush() {
        notificationRepository.save(TestDataUtil.createTestNotification(
                userA.getUserId(), NotificationType.NEW_FOLLOWER, "n1", NotificationStatus.UNREAD, Instant.now()));
        notificationRepository.save(TestDataUtil.createTestNotification(
                userA.getUserId(), NotificationType.PET_POST_LIKED, "n2", NotificationStatus.UNREAD, Instant.now()));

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

    private void warmPetPostCache() throws Exception {
        mockMvc.perform(authorized(get("/api/pet-posts/{id}", post.getPostId()), userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Cache test post"));
    }

    private void warmUserProfileCache() throws Exception {
        mockMvc.perform(authorized(get("/api/user/auth/{id}", userA.getUserId()), userBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bio").value("I love pets!"));
    }

    private static MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request, String token) {
        return request.header(AUTHORIZATION_HEADER, token);
    }

    private void mutatePostDescriptionInDb(String description) {
        post.setDescription(description);
        petPostRepository.save(post);
    }

    private void assertTtlWithin(String cacheName, UUID id, int maxSeconds) {
        long ttl = requireRedisTtl(cacheName, id);
        assertTrue(ttl <= maxSeconds, () -> "Expected TTL <= " + maxSeconds + " but was " + ttl);
    }

    private long requireRedisTtl(String cacheName, UUID id) {
        String key = findRedisCacheKey(cacheName, id);
        Long ttl = redisTemplate.getExpire(key);
        assertNotNull(ttl);
        assertTrue(ttl > 0, () -> "Expected redis TTL to be set for " + cacheName + " key " + key);
        return ttl;
    }

    private void forceCacheExpiry(String cacheName, UUID id) throws InterruptedException {
        String key = findRedisCacheKey(cacheName, id);
        redisTemplate.expire(key, Duration.ofSeconds(1));
        Thread.sleep(1100);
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
