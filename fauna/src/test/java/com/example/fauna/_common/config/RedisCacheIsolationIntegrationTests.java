package com.example.fauna._common.config;

import com.example.fauna.partner.service.impl.PartnerFeedCache;
import com.example.fauna.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

import java.util.List;
import java.util.UUID;

import static com.example.fauna._common.constant.CommonConstants.APP_CONFIG_CACHE_NAME;
import static com.example.fauna._common.constant.CommonConstants.PARTNER_FEED_CACHE_NAME;
import static com.example.fauna._common.constant.CommonConstants.PETS_CACHE_NAME;
import static com.example.fauna._common.constant.CommonConstants.PRESENCE_USER_KEY_PREFIX;
import static com.example.fauna._common.constant.CommonConstants.REVOKED_TOKENS_CACHE_NAME;
import static com.example.fauna._common.constant.CommonConstants.USER_CORE_CACHE_NAME;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RedisCacheIsolationIntegrationTests extends IntegrationTestBase {

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private PartnerFeedCache partnerFeedCache;

    @Test
    void partnerFeedEvictAll_deletesOnlyPartnerFeedKeys() {
        String suffix = UUID.randomUUID().toString();
        String firstFeedKey = "viewer-a:" + suffix;
        String secondFeedKey = "viewer-b:" + suffix;
        String petCacheKey = "pet:" + suffix;
        String userCacheKey = "user:" + suffix;
        String revokedTokenKey = "token:" + suffix;
        String appConfigKey = "config:" + suffix;
        String presenceKey = PRESENCE_USER_KEY_PREFIX + suffix;
        String rateLimitKey = "rate_limit:" + suffix + ":getFeed";

        Cache partnerFeedCacheRegion = requireCache(PARTNER_FEED_CACHE_NAME);
        Cache petsCache = requireCache(PETS_CACHE_NAME);
        Cache userCoreCache = requireCache(USER_CORE_CACHE_NAME);
        Cache revokedTokensCache = requireCache(REVOKED_TOKENS_CACHE_NAME);
        Cache appConfigCache = requireCache(APP_CONFIG_CACHE_NAME);

        partnerFeedCacheRegion.put(firstFeedKey, List.of(UUID.randomUUID()));
        partnerFeedCacheRegion.put(secondFeedKey, List.of(UUID.randomUUID()));
        petsCache.put(petCacheKey, "pet-cache-value");
        userCoreCache.put(userCacheKey, "user-cache-value");
        revokedTokensCache.put(revokedTokenKey, true);
        appConfigCache.put(appConfigKey, "app-config-value");
        redisTemplate.opsForValue().set(presenceKey, "1");
        redisTemplate.opsForValue().set(rateLimitKey, "1");

        assertTrue(redisTemplate.hasKey(PARTNER_FEED_CACHE_NAME + "::" + firstFeedKey));
        assertTrue(redisTemplate.hasKey(PARTNER_FEED_CACHE_NAME + "::" + secondFeedKey));
        assertTrue(redisTemplate.hasKey(PETS_CACHE_NAME + "::" + petCacheKey));
        assertTrue(redisTemplate.hasKey(USER_CORE_CACHE_NAME + "::" + userCacheKey));
        assertTrue(redisTemplate.hasKey(REVOKED_TOKENS_CACHE_NAME + "::" + revokedTokenKey));
        assertTrue(redisTemplate.hasKey(APP_CONFIG_CACHE_NAME + "::" + appConfigKey));
        assertTrue(redisTemplate.hasKey(presenceKey));
        assertTrue(redisTemplate.hasKey(rateLimitKey));

        partnerFeedCache.evictAll();

        assertNull(partnerFeedCacheRegion.get(firstFeedKey));
        assertNull(partnerFeedCacheRegion.get(secondFeedKey));
        assertFalse(redisTemplate.hasKey(PARTNER_FEED_CACHE_NAME + "::" + firstFeedKey));
        assertFalse(redisTemplate.hasKey(PARTNER_FEED_CACHE_NAME + "::" + secondFeedKey));

        assertEquals("pet-cache-value", petsCache.get(petCacheKey, String.class));
        assertEquals("user-cache-value", userCoreCache.get(userCacheKey, String.class));
        assertEquals(Boolean.TRUE, revokedTokensCache.get(revokedTokenKey, Boolean.class));
        assertEquals("app-config-value", appConfigCache.get(appConfigKey, String.class));
        assertEquals("1", redisTemplate.opsForValue().get(presenceKey));
        assertEquals("1", redisTemplate.opsForValue().get(rateLimitKey));
    }

    private Cache requireCache(String name) {
        Cache cache = cacheManager.getCache(name);
        assertNotNull(cache, "Missing configured cache: " + name);
        return cache;
    }
}
