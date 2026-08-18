package com.example.fauna._common.aop;

import com.example.fauna.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Set;
import java.util.concurrent.TimeUnit;

import static com.example.fauna._common.constant.CommonConstants.PUBLIC_AUTH_RATE_LIMIT_DURATION_SECONDS;
import static com.example.fauna._common.constant.CommonConstants.PUBLIC_AUTH_RATE_LIMIT_REQUESTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PublicAuthenticationRateLimitingIntegrationTests extends IntegrationTestBase {

    private static final String PRIMARY_IP = "198.51.100.120";
    private static final String SECONDARY_IP = "198.51.100.121";
    private static final String INVALID_REFRESH_TOKEN_BODY = "{\"refreshToken\":\"not-a-token\"}";

    @Test
    void publicAuthLimit_enforcesThresholdAndTtlAndSeparatesClientIpAndEndpointBuckets() throws Exception {
        for (int requestNumber = 1; requestNumber <= PUBLIC_AUTH_RATE_LIMIT_REQUESTS; requestNumber++) {
            performRefresh("/api/user/auth/refresh-token", PRIMARY_IP)
                    .andExpect(status().isUnauthorized());
        }

        String primaryKey = findOnlyRateLimitKey(PRIMARY_IP);
        assertTrue(primaryKey.contains("UserController.refreshToken"));
        assertEquals(String.valueOf(PUBLIC_AUTH_RATE_LIMIT_REQUESTS), redisTemplate.opsForValue().get(primaryKey));

        Long ttlMillis = redisTemplate.getExpire(primaryKey, TimeUnit.MILLISECONDS);
        assertNotNull(ttlMillis);
        assertTrue(ttlMillis > 0 && ttlMillis <= PUBLIC_AUTH_RATE_LIMIT_DURATION_SECONDS * 1_000L);

        performRefresh("/api/user/auth/refresh-token", PRIMARY_IP)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.error").value("Too Many Requests"))
                .andExpect(jsonPath("$.message").value(
                        "Rate limit exceeded: 120 requests per 300 seconds"
                ));

        // A rejected request must not extend the fixed window or increment its counter.
        assertEquals(String.valueOf(PUBLIC_AUTH_RATE_LIMIT_REQUESTS), redisTemplate.opsForValue().get(primaryKey));
        Long ttlAfterRejectionMillis = redisTemplate.getExpire(primaryKey, TimeUnit.MILLISECONDS);
        assertNotNull(ttlAfterRejectionMillis);
        assertTrue(ttlAfterRejectionMillis > 0 && ttlAfterRejectionMillis <= ttlMillis);

        performRefresh("/api/user/auth/refresh-token", SECONDARY_IP)
                .andExpect(status().isUnauthorized());
        performRefresh("/api/admin/refresh-token", PRIMARY_IP)
                .andExpect(status().isUnauthorized());
    }

    private ResultActions performRefresh(String endpoint, String remoteAddress) throws Exception {
        return mockMvc.perform(post(endpoint)
                .with(request -> {
                    request.setRemoteAddr(remoteAddress);
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content(INVALID_REFRESH_TOKEN_BODY));
    }

    private String findOnlyRateLimitKey(String remoteAddress) {
        Set<String> keys = redisTemplate.keys("rate_limit:ip:" + remoteAddress + ":*");
        assertNotNull(keys);
        assertEquals(1, keys.size());
        return keys.iterator().next();
    }
}
