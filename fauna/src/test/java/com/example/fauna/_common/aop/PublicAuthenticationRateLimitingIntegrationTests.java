package com.example.fauna._common.aop;

import com.example.fauna.support.IntegrationTestBase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Set;

import static com.example.fauna._common.constant.CommonConstants.PUBLIC_AUTH_RATE_LIMIT_REQUESTS;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PublicAuthenticationRateLimitingIntegrationTests extends IntegrationTestBase {

    private static final String PRIMARY_IP = "198.51.100.120";
    private static final String SECONDARY_IP = "198.51.100.121";
    private static final String INVALID_REFRESH_TOKEN_BODY = "{\"refreshToken\":\"not-a-token\"}";

    @AfterEach
    void clearPublicRateLimitKeys() {
        deleteRateLimitKeys(PRIMARY_IP);
        deleteRateLimitKeys(SECONDARY_IP);
    }

    @Test
    void publicAuthLimit_isSeparatedByClientIpAndControllerMethod() throws Exception {
        for (int requestNumber = 1; requestNumber <= PUBLIC_AUTH_RATE_LIMIT_REQUESTS; requestNumber++) {
            performRefresh("/api/user/auth/refresh-token", PRIMARY_IP)
                    .andExpect(status().isUnauthorized());
        }

        performRefresh("/api/user/auth/refresh-token", PRIMARY_IP)
                .andExpect(status().isTooManyRequests());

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

    private void deleteRateLimitKeys(String remoteAddress) {
        Set<String> keys = redisTemplate.keys("rate_limit:ip:" + remoteAddress + ":*");
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }
}
