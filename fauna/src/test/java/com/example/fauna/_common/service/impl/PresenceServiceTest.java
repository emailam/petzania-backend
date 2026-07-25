package com.example.fauna._common.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.UUID;

import static com.example.fauna._common.constant.CommonConstants.PRESENCE_TOUCH_KEY_PREFIX;
import static com.example.fauna._common.constant.CommonConstants.PRESENCE_USER_KEY_PREFIX;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PresenceServiceTest {

    @Mock
    private RedisTemplate<String, String> redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;

    private PresenceService presenceService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        presenceService = new PresenceService(redisTemplate);
    }

    @Test
    void touch_firstTime_setsPresenceAndThrottleKeys() {
        UUID userId = UUID.randomUUID();
        String throttleKey = PRESENCE_TOUCH_KEY_PREFIX + userId;
        String presenceKey = PRESENCE_USER_KEY_PREFIX + userId;
        when(redisTemplate.hasKey(throttleKey)).thenReturn(false);

        presenceService.touch(userId);

        verify(valueOperations).set(eq(presenceKey), eq("1"), any(Duration.class));
        verify(valueOperations).set(eq(throttleKey), eq("1"), any(Duration.class));
    }

    @Test
    void touch_throttled_extendsPresenceWhenKeyExists() {
        UUID userId = UUID.randomUUID();
        String throttleKey = PRESENCE_TOUCH_KEY_PREFIX + userId;
        String presenceKey = PRESENCE_USER_KEY_PREFIX + userId;
        when(redisTemplate.hasKey(throttleKey)).thenReturn(true);
        when(redisTemplate.hasKey(presenceKey)).thenReturn(true);

        presenceService.touch(userId);

        verify(redisTemplate).expire(eq(presenceKey), any(Duration.class));
        verify(valueOperations, never()).set(eq(presenceKey), any(), any(Duration.class));
    }

    @Test
    void touch_throttled_recreatesPresenceWhenMissing() {
        UUID userId = UUID.randomUUID();
        String throttleKey = PRESENCE_TOUCH_KEY_PREFIX + userId;
        String presenceKey = PRESENCE_USER_KEY_PREFIX + userId;
        when(redisTemplate.hasKey(throttleKey)).thenReturn(true);
        when(redisTemplate.hasKey(presenceKey)).thenReturn(false);

        presenceService.touch(userId);

        verify(valueOperations).set(eq(presenceKey), eq("1"), any(Duration.class));
        verify(valueOperations, never()).set(eq(throttleKey), any(), any(Duration.class));
    }

    @Test
    void isOnline_delegatesToHasKey() {
        UUID userId = UUID.randomUUID();
        when(redisTemplate.hasKey(PRESENCE_USER_KEY_PREFIX + userId)).thenReturn(true);

        assertTrue(presenceService.isOnline(userId));
    }

    @Test
    void isOnline_falseWhenKeyMissing() {
        UUID userId = UUID.randomUUID();
        when(redisTemplate.hasKey(PRESENCE_USER_KEY_PREFIX + userId)).thenReturn(false);

        assertFalse(presenceService.isOnline(userId));
    }

    @Test
    void clear_deletesBothKeys() {
        UUID userId = UUID.randomUUID();

        presenceService.clear(userId);

        verify(redisTemplate).delete(PRESENCE_USER_KEY_PREFIX + userId);
        verify(redisTemplate).delete(PRESENCE_TOUCH_KEY_PREFIX + userId);
    }
}
