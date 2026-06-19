package com.example.fauna.service;

import com.example.fauna.service._impl.user_management.PresenceService;
import com.example.fauna.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.util.UUID;

import static com.example.fauna.constant.Constants.PRESENCE_TOUCH_KEY_PREFIX;
import static com.example.fauna.constant.Constants.PRESENCE_USER_KEY_PREFIX;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class PresenceServiceTest extends IntegrationTestBase {

    @Autowired
    private PresenceService presenceService;

    @Test
    void touch_marksUserOnline() {
        UUID userId = UUID.randomUUID();

        presenceService.touch(userId);

        assertTrue(presenceService.isOnline(userId));
        assertTrue(redisTemplate.hasKey(PRESENCE_USER_KEY_PREFIX + userId));
    }

    @Test
    void touch_isThrottled_recreatesPresenceWhenMissing() {
        UUID userId = UUID.randomUUID();
        presenceService.touch(userId);

        redisTemplate.delete(PRESENCE_USER_KEY_PREFIX + userId);
        presenceService.touch(userId);

        assertTrue(presenceService.isOnline(userId));
        assertTrue(Boolean.TRUE.equals(redisTemplate.hasKey(PRESENCE_TOUCH_KEY_PREFIX + userId)));
    }

    @Test
    void touch_isThrottled_extendsPresenceWhenKeyExists() {
        UUID userId = UUID.randomUUID();
        presenceService.touch(userId);

        redisTemplate.expire(PRESENCE_USER_KEY_PREFIX + userId, Duration.ofSeconds(10));
        presenceService.touch(userId);

        Long ttl = redisTemplate.getExpire(PRESENCE_USER_KEY_PREFIX + userId);
        assertTrue(ttl != null && ttl > 10);
    }

    @Test
    void clear_removesOnlineStatus() {
        UUID userId = UUID.randomUUID();
        presenceService.touch(userId);

        presenceService.clear(userId);

        assertFalse(presenceService.isOnline(userId));
    }
}
