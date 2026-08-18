package com.example.fauna._common.aop;

import com.example.fauna.admin.model.entity.Admin;
import com.example.fauna.admin.service.contract.IAdminService;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.UUID;

import static com.example.fauna._common.constant.CommonConstants.RATE_LIMIT_DEFAULT_REQUESTS;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class RateLimitingIntegrationTests extends IntegrationTestBase {

    @Autowired
    private IAdminService adminService;

    private String adminToken;
    private String secondAdminToken;
    private UUID adminId;

    @BeforeEach
    void setupActors() throws Exception {
        Admin admin = adminService.saveAdmin(TestDataUtil.createAdmin("adminA"));
        adminId = admin.getAdminId();
        adminToken = obtainAdminToken(admin.getUsername(), DEFAULT_PASSWORD);

        Admin secondAdmin = adminService.saveAdmin(TestDataUtil.createAdmin("adminB"));
        secondAdminToken = obtainAdminToken(secondAdmin.getUsername(), DEFAULT_PASSWORD);
    }

    @Test
    void rateLimit_authenticatedEndpoint_enforcesLimitAndSeparatesMethodAndJwtBuckets() throws Exception {
        String limitedEndpoint = "/api/admin/get-all";

        for (int i = 0; i < RATE_LIMIT_DEFAULT_REQUESTS; i++) {
            mockMvc.perform(get(limitedEndpoint)
                            .with(sharedClientIp())
                            .header("Authorization", adminToken)
                            .contentType(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(get(limitedEndpoint)
                        .with(sharedClientIp())
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isTooManyRequests());

        // Same JWT identity and IP, but a different controller method, has a separate bucket.
        mockMvc.perform(get("/api/admin/{id}", adminId)
                        .with(sharedClientIp())
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());

        // Same IP and controller method, but a different JWT identity, has a separate bucket.
        mockMvc.perform(get(limitedEndpoint)
                        .with(sharedClientIp())
                        .header("Authorization", secondAdminToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());
    }

    private static RequestPostProcessor sharedClientIp() {
        return request -> {
            request.setRemoteAddr("198.51.100.200");
            return request;
        };
    }
}
