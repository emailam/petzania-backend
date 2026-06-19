package com.example.fauna.controller;

import com.example.fauna.TestDataUtil;
import com.example.fauna.model.entity.user_management.Admin;
import com.example.fauna.model.entity.user_management.User;
import com.example.fauna.service.user_management.IAdminService;
import com.example.fauna.service.user_management.IUserService;
import com.example.fauna.support.IntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

import java.util.Map;

import static com.example.fauna.constant.Constants.MAINTENANCE_CONFIG_KEY;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

public class MaintenanceIntegrationTests extends IntegrationTestBase {

    private static final String CUSTOM_MESSAGE = "Deploying v2 — back in 15 minutes";

    @Autowired
    private IAdminService adminService;

    @Autowired
    private IUserService userService;

    private Admin superAdmin;
    private String superAdminToken;
    private String adminToken;
    private String superAdminRefreshToken;
    private User user;

    @BeforeEach
    void setUpMaintenanceTests() throws Exception {
        superAdmin = TestDataUtil.createSuperAdmin("maintSuperAdmin");
        adminService.saveAdmin(superAdmin);
        superAdminToken = obtainAdminToken(superAdmin.getUsername(), DEFAULT_PASSWORD);
        superAdminRefreshToken = obtainAdminRefreshToken(superAdmin.getUsername(), DEFAULT_PASSWORD);

        Admin admin = TestDataUtil.createAdmin("maintAdmin");
        adminService.saveAdmin(admin);
        adminToken = obtainAdminToken(admin.getUsername(), DEFAULT_PASSWORD);

        user = userService.saveUser(TestDataUtil.createTestUser("maintUser"));
    }

    // --- Status endpoint ---

    @Test
    void defaultStatus_showsMaintenanceDisabled() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/status"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(jsonPath("$.maintenance.enabled", is(false)))
                .andExpect(jsonPath("$.maintenance.message").exists());
    }

    @Test
    void statusEndpoint_availableDuringMaintenance() throws Exception {
        enableMaintenance(CUSTOM_MESSAGE);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/status"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(jsonPath("$.maintenance.enabled", is(true)))
                .andExpect(jsonPath("$.maintenance.message", is(CUSTOM_MESSAGE)));
    }

    @Test
    void statusEndpoint_reflectsMessageAfterConfigUpdate() throws Exception {
        enableMaintenance("First message");
        enableMaintenance("Updated message");

        mockMvc.perform(MockMvcRequestBuilders.get("/api/status"))
                .andExpect(jsonPath("$.maintenance.message", is("Updated message")));
    }

    // --- User blocking ---

    @Test
    void enableMaintenance_blocksAuthenticatedUserApi() throws Exception {
        String userToken = obtainAccessToken(user.getEmail(), DEFAULT_PASSWORD);
        enableMaintenance(CUSTOM_MESSAGE);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/user/auth/{userId}", user.getUserId())
                        .header("Authorization", userToken))
                .andExpect(MockMvcResultMatchers.status().isServiceUnavailable())
                .andExpect(jsonPath("$.status", is(503)))
                .andExpect(jsonPath("$.error", is("Service Unavailable")))
                .andExpect(jsonPath("$.message", is(CUSTOM_MESSAGE)));
    }

    @Test
    void enableMaintenance_blocksUnauthenticatedApi() throws Exception {
        enableMaintenance(CUSTOM_MESSAGE);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/user/auth/users"))
                .andExpect(MockMvcResultMatchers.status().isServiceUnavailable())
                .andExpect(jsonPath("$.message", is(CUSTOM_MESSAGE)));
    }

    @Test
    void enableMaintenance_blocksUserLogin() throws Exception {
        enableMaintenance(CUSTOM_MESSAGE);

        String loginPayload = objectMapper.writeValueAsString(Map.of(
                "email", user.getEmail(),
                "password", DEFAULT_PASSWORD
        ));

        mockMvc.perform(MockMvcRequestBuilders.post("/api/user/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(MockMvcResultMatchers.status().isServiceUnavailable())
                .andExpect(jsonPath("$.message", is(CUSTOM_MESSAGE)));
    }

    @Test
    void enableMaintenance_blocksUserSignup() throws Exception {
        enableMaintenance(CUSTOM_MESSAGE);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/user/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "newuser@test.com",
                                "password", DEFAULT_PASSWORD,
                                "username", "newuser"
                        ))))
                .andExpect(MockMvcResultMatchers.status().isServiceUnavailable());
    }

    @Test
    void enableMaintenance_blocksUserRefreshToken() throws Exception {
        String refreshToken = obtainUserRefreshToken(user.getEmail(), DEFAULT_PASSWORD);
        enableMaintenance(CUSTOM_MESSAGE);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/user/auth/refresh-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(MockMvcResultMatchers.status().isServiceUnavailable());
    }

    @Test
    void disableMaintenance_restoresUserApi() throws Exception {
        enableMaintenance(CUSTOM_MESSAGE);
        disableMaintenance(CUSTOM_MESSAGE);
        String userToken = obtainAccessToken(user.getEmail(), DEFAULT_PASSWORD);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/user/auth/{userId}", user.getUserId())
                        .header("Authorization", userToken))
                .andExpect(MockMvcResultMatchers.status().isOk());
    }

    // --- Admin bypass & allowlist ---

    @Test
    void enableMaintenance_allowsAdminApiWithToken() throws Exception {
        enableMaintenance(CUSTOM_MESSAGE);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/admin/config/{key}", MAINTENANCE_CONFIG_KEY)
                        .header("Authorization", adminToken))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(jsonPath("$.value.enabled", is(true)))
                .andExpect(jsonPath("$.value.message", is(CUSTOM_MESSAGE)));
    }

    @Test
    void enableMaintenance_allowsUnauthenticatedAdminLogin() throws Exception {
        enableMaintenance(CUSTOM_MESSAGE);

        String loginPayload = objectMapper.writeValueAsString(Map.of(
                "username", superAdmin.getUsername(),
                "password", DEFAULT_PASSWORD
        ));

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(jsonPath("$.tokenDTO.accessToken").exists());
    }

    @Test
    void enableMaintenance_allowsAdminRefreshTokenWithoutAccessToken() throws Exception {
        enableMaintenance(CUSTOM_MESSAGE);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/refresh-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", superAdminRefreshToken))))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(jsonPath("$.accessToken").exists());
    }

    @Test
    void superAdminCanDisableMaintenanceViaConfigUpdate() throws Exception {
        enableMaintenance(CUSTOM_MESSAGE);

        disableMaintenance(CUSTOM_MESSAGE);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/status"))
                .andExpect(jsonPath("$.maintenance.enabled", is(false)));

        String userToken = obtainAccessToken(user.getEmail(), DEFAULT_PASSWORD);
        mockMvc.perform(MockMvcRequestBuilders.get("/api/user/auth/{userId}", user.getUserId())
                        .header("Authorization", userToken))
                .andExpect(MockMvcResultMatchers.status().isOk());
    }

    // --- Admin config API ---

    @Test
    void updateConfig_nonSuperAdminForbidden() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("enabled", true, "message", "Deploying"));

        mockMvc.perform(MockMvcRequestBuilders.put("/api/admin/config/{key}", MAINTENANCE_CONFIG_KEY)
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(MockMvcResultMatchers.status().isForbidden());
    }

    @Test
    void getConfig_unknownKey_returnsNotFound() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/admin/config/{key}", "nonexistent")
                        .header("Authorization", superAdminToken))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
    }

    @Test
    void updateConfig_recordsUpdatedBySuperAdmin() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("enabled", true, "message", CUSTOM_MESSAGE));

        mockMvc.perform(MockMvcRequestBuilders.put("/api/admin/config/{key}", MAINTENANCE_CONFIG_KEY)
                        .header("Authorization", superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(jsonPath("$.key", is(MAINTENANCE_CONFIG_KEY)))
                .andExpect(jsonPath("$.value.enabled", is(true)))
                .andExpect(jsonPath("$.value.message", is(CUSTOM_MESSAGE)))
                .andExpect(jsonPath("$.updatedBy", is(superAdmin.getAdminId().toString())))
                .andExpect(jsonPath("$.updatedAt").exists());
    }

    @Test
    void getConfig_returnsJsonValueShape() throws Exception {
        enableMaintenance(CUSTOM_MESSAGE);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/admin/config/{key}", MAINTENANCE_CONFIG_KEY)
                        .header("Authorization", superAdminToken))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(jsonPath("$.key", is(MAINTENANCE_CONFIG_KEY)))
                .andExpect(jsonPath("$.value.enabled", is(true)))
                .andExpect(jsonPath("$.value.message", is(CUSTOM_MESSAGE)));
    }

    // --- helpers ---

    private void enableMaintenance(String message) throws Exception {
        updateMaintenanceConfig(true, message);
    }

    private void disableMaintenance(String message) throws Exception {
        updateMaintenanceConfig(false, message);
    }

    private void updateMaintenanceConfig(boolean enabled, String message) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("enabled", enabled, "message", message));
        mockMvc.perform(MockMvcRequestBuilders.put("/api/admin/config/{key}", MAINTENANCE_CONFIG_KEY)
                        .header("Authorization", superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(MockMvcResultMatchers.status().isOk());
    }

    private String obtainAdminRefreshToken(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password
                        ))))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn();

        JsonNode jsonNode = objectMapper.readTree(result.getResponse().getContentAsString());
        return jsonNode.get("tokenDTO").get("refreshToken").asText();
    }

    private String obtainUserRefreshToken(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.post("/api/user/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password
                        ))))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn();

        JsonNode jsonNode = objectMapper.readTree(result.getResponse().getContentAsString());
        return jsonNode.get("tokenDTO").get("refreshToken").asText();
    }
}
