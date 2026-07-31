package com.example.fauna._common.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RateLimitServiceTest {

    @Mock
    private RedisTemplate<String, String> redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;

    private RateLimitService rateLimitService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        rateLimitService = new RateLimitService(redisTemplate);
    }

    @Test
    void isAllowed_firstRequest_setsCounterToOneWithTtl() {
        String key = "rate_limit:user@x.com:Foo.bar()";
        when(valueOperations.get(key)).thenReturn(null);

        assertTrue(rateLimitService.isAllowed("user@x.com", "Foo.bar()", 50, 60));

        verify(valueOperations).set(eq(key), eq("1"), eq(Duration.ofSeconds(60)));
        verify(valueOperations, never()).increment(any());
    }

    @Test
    void isAllowed_existingCount_incrementsNumerically() {
        String key = "rate_limit:user@x.com:Foo.bar()";
        when(valueOperations.get(key)).thenReturn("9");

        assertTrue(rateLimitService.isAllowed("user@x.com", "Foo.bar()", 50, 60));

        // Redis INCR: "9" -> "10", not string concat "91"
        verify(valueOperations).increment(key);
        verify(valueOperations, never()).set(any(), any(), any(Duration.class));
    }

    @Test
    void isAllowed_atLimit_deniesWithoutIncrement() {
        String key = "rate_limit:user@x.com:Foo.bar()";
        when(valueOperations.get(key)).thenReturn("50");

        assertFalse(rateLimitService.isAllowed("user@x.com", "Foo.bar()", 50, 60));

        verify(valueOperations, never()).increment(any());
    }
}
