package com.example.fauna.app.controller;

import com.example.fauna.admin.model.entity.Admin;
import com.example.fauna.admin.service.contract.IAdminService;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

import java.util.Map;

import static com.example.fauna.app.constant.AppConstants.MAINTENANCE_CONFIG_KEY;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

public class AppConfigIntegrationTests extends IntegrationTestBase {

    @Autowired
    private IAdminService adminService;

    private Admin superAdmin;
    private String superAdminToken;
    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        superAdmin = TestDataUtil.createSuperAdmin("configSuperAdmin");
        adminService.saveAdmin(superAdmin);
        superAdminToken = obtainAdminToken(superAdmin.getUsername(), DEFAULT_PASSWORD);

        Admin admin = TestDataUtil.createAdmin("configAdmin");
        adminService.saveAdmin(admin);
        adminToken = obtainAdminToken(admin.getUsername(), DEFAULT_PASSWORD);
    }

    @Test
    void getConfig_isPublic_andReturnsSeededJson() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/config/{key}", MAINTENANCE_CONFIG_KEY))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(jsonPath("$.key", is(MAINTENANCE_CONFIG_KEY)))
                .andExpect(jsonPath("$.value.enabled", is(false)))
                .andExpect(jsonPath("$.value.message").exists());
    }

    @Test
    void getConfig_unknownKey_returnsNotFound() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/config/{key}", "nonexistent"))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
    }

    @Test
    void upsertConfig_nonSuperAdminForbidden() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("enabled", true, "message", "Deploying"));

        mockMvc.perform(MockMvcRequestBuilders.put("/api/config/{key}", MAINTENANCE_CONFIG_KEY)
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(MockMvcResultMatchers.status().isForbidden());
    }

    @Test
    void upsertConfig_superAdminUpdatesValue() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("enabled", true, "message", "Back soon"));

        mockMvc.perform(MockMvcRequestBuilders.put("/api/config/{key}", MAINTENANCE_CONFIG_KEY)
                        .header("Authorization", superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(jsonPath("$.key", is(MAINTENANCE_CONFIG_KEY)))
                .andExpect(jsonPath("$.value.enabled", is(true)))
                .andExpect(jsonPath("$.value.message", is("Back soon")))
                .andExpect(jsonPath("$.updatedBy", is(superAdmin.getAdminId().toString())))
                .andExpect(jsonPath("$.updatedAt").exists());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/config/{key}", MAINTENANCE_CONFIG_KEY))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(jsonPath("$.value.enabled", is(true)))
                .andExpect(jsonPath("$.value.message", is("Back soon")));
    }

    @Test
    void upsertConfig_superAdminCreatesNewKey() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("minVersion", "1.2.0"));

        mockMvc.perform(MockMvcRequestBuilders.put("/api/config/{key}", "min_app_version")
                        .header("Authorization", superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(jsonPath("$.key", is("min_app_version")))
                .andExpect(jsonPath("$.value.minVersion", is("1.2.0")));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/config/{key}", "min_app_version"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(jsonPath("$.value.minVersion", is("1.2.0")));
    }
}
