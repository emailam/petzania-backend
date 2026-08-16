package com.example.fauna.app.filter;

import com.example.fauna.admin.model.dto.AdminLogoutDTO;
import com.example.fauna.admin.model.dto.LoginAdminDTO;
import com.example.fauna.admin.model.entity.Admin;
import com.example.fauna.admin.service.contract.IAdminService;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.dto.login.LoginUserDTO;
import com.example.fauna.user.model.dto.user.RegisterUserDTO;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.service.contract.IUserService;
import com.example.fauna._common.model.dto.RefreshTokenDTO;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

import java.util.Map;

import static com.example.fauna.app.constant.AppConstants.MAINTENANCE_CONFIG_KEY;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

class MaintenanceFilterIntegrationTests extends IntegrationTestBase {

    private static final String CUSTOM_MESSAGE = "Scheduled maintenance in progress";

    @Autowired
    private IAdminService adminService;

    @Autowired
    private IUserService userService;

    private Admin superAdmin;
    private String superAdminToken;
    private String adminToken;
    private User user;
    private String userToken;

    @BeforeEach
    void setUpMaintenanceTests() throws Exception {
        superAdmin = TestDataUtil.createSuperAdmin("maintSuperAdmin");
        adminService.saveAdmin(superAdmin);
        superAdminToken = obtainAdminToken(superAdmin.getUsername(), DEFAULT_PASSWORD);

        Admin admin = TestDataUtil.createAdmin("maintAdmin");
        adminService.saveAdmin(admin);
        adminToken = obtainAdminToken(admin.getUsername(), DEFAULT_PASSWORD);

        user = userService.saveUser(TestDataUtil.createTestUser("maintUser"));
        userToken = obtainAccessToken(user.getEmail(), DEFAULT_PASSWORD);
    }

    @Test
    void maintenanceOff_allowsUserApi() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/user/auth/{userId}", user.getUserId())
                        .header("Authorization", userToken))
                .andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    void enableMaintenance_publicConfigReadShowsEnabled() throws Exception {
        setMaintenance(true, CUSTOM_MESSAGE);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/config/{key}", MAINTENANCE_CONFIG_KEY))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(jsonPath("$.value.enabled", is(true)))
                .andExpect(jsonPath("$.value.message", is(CUSTOM_MESSAGE)));
    }

    @Test
    void enableMaintenance_blocksAuthenticatedUserApi() throws Exception {
        setMaintenance(true, CUSTOM_MESSAGE);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/user/auth/{userId}", user.getUserId())
                        .header("Authorization", userToken))
                .andExpect(MockMvcResultMatchers.status().isServiceUnavailable())
                .andExpect(jsonPath("$.status", is(503)))
                .andExpect(jsonPath("$.error", is("Service Unavailable")))
                .andExpect(jsonPath("$.message", is(CUSTOM_MESSAGE)));
    }

    @Test
    void enableMaintenance_blocksUnauthenticatedApi() throws Exception {
        setMaintenance(true, CUSTOM_MESSAGE);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/user/auth/suggested"))
                .andExpect(MockMvcResultMatchers.status().isServiceUnavailable())
                .andExpect(jsonPath("$.message", is(CUSTOM_MESSAGE)));
    }

    @Test
    void enableMaintenance_blocksUserLogin() throws Exception {
        setMaintenance(true, CUSTOM_MESSAGE);

        LoginUserDTO login = new LoginUserDTO();
        login.setEmail(user.getEmail());
        login.setPassword(DEFAULT_PASSWORD);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/user/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(MockMvcResultMatchers.status().isServiceUnavailable())
                .andExpect(jsonPath("$.message", is(CUSTOM_MESSAGE)));
    }

    @Test
    void enableMaintenance_blocksUserSignup() throws Exception {
        setMaintenance(true, CUSTOM_MESSAGE);

        RegisterUserDTO dto = new RegisterUserDTO();
        dto.setUsername("blockedSignup");
        dto.setEmail("blocked@example.com");
        dto.setPassword(DEFAULT_PASSWORD);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/user/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(MockMvcResultMatchers.status().isServiceUnavailable())
                .andExpect(jsonPath("$.message", is(CUSTOM_MESSAGE)));
    }

    @Test
    void enableMaintenance_blocksUserRefreshToken() throws Exception {
        String refreshToken = obtainUserRefreshToken(user.getEmail(), DEFAULT_PASSWORD);
        setMaintenance(true, CUSTOM_MESSAGE);

        RefreshTokenDTO refreshTokenDTO = new RefreshTokenDTO();
        refreshTokenDTO.setRefreshToken(refreshToken);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/user/auth/refresh-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshTokenDTO)))
                .andExpect(MockMvcResultMatchers.status().isServiceUnavailable())
                .andExpect(jsonPath("$.message", is(CUSTOM_MESSAGE)));
    }

    @Test
    void enableMaintenance_allowsUnauthenticatedAdminLogin() throws Exception {
        setMaintenance(true, CUSTOM_MESSAGE);

        LoginAdminDTO login = new LoginAdminDTO();
        login.setUsername(superAdmin.getUsername());
        login.setPassword(DEFAULT_PASSWORD);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(jsonPath("$.tokenDTO.accessToken").exists());
    }

    @Test
    void enableMaintenance_allowsAdminRefreshTokenWithoutAccessToken() throws Exception {
        String refreshToken = obtainAdminRefreshToken(superAdmin.getUsername(), DEFAULT_PASSWORD);
        setMaintenance(true, CUSTOM_MESSAGE);

        RefreshTokenDTO refreshTokenDTO = new RefreshTokenDTO();
        refreshTokenDTO.setRefreshToken(refreshToken);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/refresh-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshTokenDTO)))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(jsonPath("$.accessToken").exists());
    }

    @Test
    void enableMaintenance_allowsAdminApiWithToken() throws Exception {
        setMaintenance(true, CUSTOM_MESSAGE);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/admin/get-all")
                        .header("Authorization", adminToken))
                .andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    void enableMaintenance_blocksAdminApiWithoutToken() throws Exception {
        setMaintenance(true, CUSTOM_MESSAGE);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/admin/get-all"))
                .andExpect(MockMvcResultMatchers.status().isServiceUnavailable())
                .andExpect(jsonPath("$.message", is(CUSTOM_MESSAGE)));
    }

    @Test
    void enableMaintenance_allowsSuperAdminConfigUpsert() throws Exception {
        setMaintenance(true, "First message");

        mockMvc.perform(MockMvcRequestBuilders.put("/api/config/{key}", MAINTENANCE_CONFIG_KEY)
                        .header("Authorization", superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "enabled", true,
                                "message", "Updated message"))))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(jsonPath("$.value.message", is("Updated message")));
    }

    @Test
    void disableMaintenance_restoresUserApi() throws Exception {
        setMaintenance(true, CUSTOM_MESSAGE);
        setMaintenance(false, CUSTOM_MESSAGE);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/user/auth/{userId}", user.getUserId())
                        .header("Authorization", userToken))
                .andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    void enableMaintenance_allowsAdminLogoutWithToken() throws Exception {
        Admin admin = TestDataUtil.createAdmin("logoutAdmin");
        adminService.saveAdmin(admin);

        LoginAdminDTO loginAdminDTO = new LoginAdminDTO();
        loginAdminDTO.setUsername(admin.getUsername());
        loginAdminDTO.setPassword(DEFAULT_PASSWORD);

        MvcResult loginResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginAdminDTO)))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String accessToken = loginJson.get("tokenDTO").get("accessToken").asText();
        String refreshToken = loginJson.get("tokenDTO").get("refreshToken").asText();

        setMaintenance(true, CUSTOM_MESSAGE);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/logout")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AdminLogoutDTO(admin.getUsername(), refreshToken))))
                .andExpect(MockMvcResultMatchers.status().isOk());
    }

    private void setMaintenance(boolean enabled, String message) throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.put("/api/config/{key}", MAINTENANCE_CONFIG_KEY)
                        .header("Authorization", superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "enabled", enabled,
                                "message", message))))
                .andExpect(MockMvcResultMatchers.status().isOk());
    }

    private String obtainUserRefreshToken(String email, String password) throws Exception {
        LoginUserDTO login = new LoginUserDTO();
        login.setEmail(email);
        login.setPassword(password);

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.post("/api/user/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("tokenDTO").get("refreshToken").asText();
    }

    private String obtainAdminRefreshToken(String username, String password) throws Exception {
        LoginAdminDTO login = new LoginAdminDTO();
        login.setUsername(username);
        login.setPassword(password);

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("tokenDTO").get("refreshToken").asText();
    }
}
