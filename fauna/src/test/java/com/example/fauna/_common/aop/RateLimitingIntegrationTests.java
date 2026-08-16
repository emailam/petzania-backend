package com.example.fauna._common.aop;

import com.example.fauna.admin.model.entity.Admin;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.admin.service.contract.IAdminService;
import com.example.fauna.user.service.contract.IUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static com.example.fauna._common.constant.CommonConstants.RATE_LIMIT_DEFAULT_REQUESTS;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class RateLimitingIntegrationTests extends IntegrationTestBase {

    @Autowired
    private IAdminService adminService;
    @Autowired
    private IUserService userService;

    private String adminToken;
    private String userToken;

    @BeforeEach
    void setupActors() throws Exception {
        adminService.saveAdmin(TestDataUtil.createSuperAdmin("superAdminA"));

        Admin admin = TestDataUtil.createAdmin("adminA");
        adminService.saveAdmin(admin);
        adminToken = obtainAdminToken(admin.getUsername(), DEFAULT_PASSWORD);

        User user = TestDataUtil.createTestUser("userA");
        userService.saveUser(user);
        userToken = obtainAccessToken(user.getEmail(), DEFAULT_PASSWORD);
    }

    @Test
    void rateLimit_getRequest_exceedsLimit_returnsTooManyRequests() throws Exception {
        String endpoint = "/api/admin/get-all";

        for (int i = 0; i < RATE_LIMIT_DEFAULT_REQUESTS; i++) {
            mockMvc.perform(get(endpoint)
                            .header("Authorization", adminToken)
                            .contentType(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(get(endpoint)
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void rateLimit_differentEndpoints_haveSeparateLimits() throws Exception {
        String endpoint1 = "/api/admin/get-all";
        String endpoint2 = "/api/user/auth/suggested";

        for (int i = 0; i < RATE_LIMIT_DEFAULT_REQUESTS; i++) {
            mockMvc.perform(get(endpoint1)
                            .header("Authorization", adminToken)
                            .contentType(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(get(endpoint1)
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isTooManyRequests());

        // A different user + method key must still be allowed (i.e. not rate limited).
        mockMvc.perform(get(endpoint2)
                        .header("Authorization", userToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().is2xxSuccessful());
    }
}
