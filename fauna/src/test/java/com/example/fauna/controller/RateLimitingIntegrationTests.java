package com.example.fauna.controller;

import com.example.fauna.TestDataUtil;
import com.example.fauna.model.entity.user_management.Admin;
import com.example.fauna.model.entity.user_management.User;
import com.example.fauna.service.user_management.IAdminService;
import com.example.fauna.service.user_management.IUserService;
import com.example.fauna.support.IntegrationTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

public class RateLimitingIntegrationTests extends IntegrationTestBase {

    @Autowired
    private IAdminService adminService;
    @Autowired
    private IUserService userService;

    private final int DEFAULT_RATE_LIMIT = 50;
    private String adminToken;
    private String userToken;

    @BeforeEach
    public void setup() throws Exception {
        Admin superAdmin = TestDataUtil.createSuperAdmin("superAdminA");
        adminService.saveAdmin(superAdmin);

        Admin admin = TestDataUtil.createAdmin("adminA");
        adminService.saveAdmin(admin);
        adminToken = obtainAdminToken(admin.getUsername(), DEFAULT_PASSWORD);

        User user = TestDataUtil.createTestUser("userA");
        userService.saveUser(user);
        userToken = obtainAccessToken(user.getEmail(), DEFAULT_PASSWORD);
    }

    @Test
    public void testRateLimit_GET_Request_ExceedsLimit_ShouldFail() throws Exception {
        String endpoint = "/api/admin/get-all";

        for (int i = 0; i < DEFAULT_RATE_LIMIT; i++) {
            mockMvc.perform(MockMvcRequestBuilders.get(endpoint)
                            .header("Authorization", adminToken)
                            .contentType(MediaType.APPLICATION_JSON))
                    .andExpect(MockMvcResultMatchers.status().isOk());
        }

        mockMvc.perform(MockMvcRequestBuilders.get(endpoint)
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isTooManyRequests());
    }

    @Test
    public void testRateLimit_DifferentEndpoints_ShouldHaveSeparateLimits() throws Exception {
        String endpoint1 = "/api/admin/get-all";
        String endpoint2 = "/api/user/auth/users";

        for (int i = 0; i < DEFAULT_RATE_LIMIT; i++) {
            mockMvc.perform(MockMvcRequestBuilders.get(endpoint1)
                            .header("Authorization", adminToken)
                            .contentType(MediaType.APPLICATION_JSON))
                    .andExpect(MockMvcResultMatchers.status().isOk());
        }

        mockMvc.perform(MockMvcRequestBuilders.get(endpoint1)
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isTooManyRequests());

        mockMvc.perform(MockMvcRequestBuilders.get(endpoint2)
                        .header("Authorization", userToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isOk());
    }
}
