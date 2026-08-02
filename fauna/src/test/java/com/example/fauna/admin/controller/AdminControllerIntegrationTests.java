package com.example.fauna.admin.controller;

import com.example.fauna.admin.support.AdminTestData;
import com.example.fauna.admin.model.dto.AdminDTO;
import com.example.fauna.admin.model.dto.AdminLogoutDTO;
import com.example.fauna.admin.model.dto.LoginAdminDTO;
import com.example.fauna._common.model.dto.RefreshTokenDTO;
import com.example.fauna.admin.model.entity.Admin;
import com.example.fauna.admin.model.enums.AdminRole;
import com.example.fauna.admin.service.contract.IAdminService;
import com.example.fauna.support.IntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;

public class AdminControllerIntegrationTests extends IntegrationTestBase {

    @Autowired
    private IAdminService adminService;

    private String superAdminToken;
    private String adminToken;
    private UUID superAdminId;

    @BeforeEach
    public void setup() throws Exception {
        Admin superAdmin = adminService.saveAdmin(AdminTestData.createSuperAdmin("superAdminA"));
        superAdminId = superAdmin.getAdminId();
        superAdminToken = obtainAdminToken(superAdmin.getUsername(), DEFAULT_PASSWORD);

        Admin admin = AdminTestData.createAdmin("adminA");
        adminService.saveAdmin(admin);
        adminToken = obtainAdminToken(admin.getUsername(), DEFAULT_PASSWORD);
    }

    @Test
    public void testCreateAdmin_ValidDataAsSuperAdmin_ShouldReturnCreated() throws Exception {
        AdminDTO adminDTO = new AdminDTO();
        UUID adminId = UUID.randomUUID();
        adminDTO.setAdminId(adminId);
        adminDTO.setUsername("newAdminUser");
        adminDTO.setPassword("ValidPass123!");
        adminDTO.setAdminRole(AdminRole.ADMIN);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/create")
                        .header("Authorization", superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminDTO)))
                .andExpect(MockMvcResultMatchers.status().isCreated())
                .andExpect(MockMvcResultMatchers.jsonPath("$.username").value(adminDTO.getUsername()))
                .andExpect(MockMvcResultMatchers.jsonPath("$.adminRole").value(adminDTO.getAdminRole().toString()));
    }

    @Test
    public void testCreateAdmin_InvalidPasswordFormat_ShouldReturnNotAcceptable() throws Exception {
        AdminDTO adminDTO = new AdminDTO();
        adminDTO.setUsername("newAdmin");
        adminDTO.setPassword("weak");
        adminDTO.setAdminRole(AdminRole.ADMIN);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/create")
                        .header("Authorization", superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminDTO)))
                .andExpect(MockMvcResultMatchers.status().isNotAcceptable());
    }

    @Test
    public void testCreateAdmin_MissingRequiredFields_ShouldReturnNotAcceptable() throws Exception {
        AdminDTO adminDTO = new AdminDTO();

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/create")
                        .header("Authorization", superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminDTO)))
                .andExpect(MockMvcResultMatchers.status().isNotAcceptable());
    }

    @Test
    public void testCreateAdmin_AsRegularAdmin_ShouldReturnForbidden() throws Exception {
        AdminDTO adminDTO = new AdminDTO();
        adminDTO.setUsername("newAdminUser");
        adminDTO.setPassword("ValidPass123!");
        adminDTO.setAdminRole(AdminRole.ADMIN);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/create")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminDTO)))
                .andExpect(MockMvcResultMatchers.status().isForbidden());
    }

    @Test
    public void testGetAdminById_AdminNotFound_ShouldReturnNotFound() throws Exception {
        UUID nonExistentId = UUID.randomUUID();

        mockMvc.perform(MockMvcRequestBuilders.get("/api/admin/{id}", nonExistentId)
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
    }

    @Test
    public void testDeleteAdminById_AdminNotFound_ShouldReturnNotFound() throws Exception {
        UUID nonExistentId = UUID.randomUUID();

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/admin/delete/{id}", nonExistentId)
                        .header("Authorization", superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
    }

    @Test
    public void testCreateAdmin_Unauthenticated_ShouldReturnUnauthorized() throws Exception {
        AdminDTO adminDTO = new AdminDTO();
        adminDTO.setUsername("newAdminUser");
        adminDTO.setPassword("ValidPass123!");
        adminDTO.setAdminRole(AdminRole.ADMIN);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminDTO)))
                .andExpect(MockMvcResultMatchers.status().isUnauthorized());
    }

    @Test
    public void testCreateAdmin_UsernameAlreadyExists_ShouldReturnConflict() throws Exception {
        AdminDTO adminDTO = new AdminDTO();
        adminDTO.setUsername("adminA");
        adminDTO.setPassword("ValidPass123!");
        adminDTO.setAdminRole(AdminRole.ADMIN);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/create")
                        .header("Authorization", superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminDTO)))
                .andExpect(MockMvcResultMatchers.status().isConflict())
                .andExpect(MockMvcResultMatchers.content().string(containsString("Username already exists")));
    }

    @Test
    public void testGetAdminById_AdminExists_ShouldReturnAdmin() throws Exception {
        Admin admin = AdminTestData.createAdmin("adminB");
        Admin savedAdmin = adminService.saveAdmin(admin);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/admin/{id}", savedAdmin.getAdminId())
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.adminId").value(savedAdmin.getAdminId().toString()))
                .andExpect(MockMvcResultMatchers.jsonPath("$.username").value(savedAdmin.getUsername()));
    }

    @Test
    public void testGetAdminById_Unauthorized_ShouldReturnUnAuthorized() throws Exception {
        Admin admin = AdminTestData.createAdmin("adminB");
        Admin savedAdmin = adminService.saveAdmin(admin);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/admin/{id}", savedAdmin.getAdminId())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isUnauthorized());
    }

    @Test
    public void testDeleteAdminById_AsSuperAdmin_ShouldReturnNoContent() throws Exception {
        Admin adminToDelete = AdminTestData.createAdmin("adminB");
        Admin savedAdmin = adminService.saveAdmin(adminToDelete);

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/admin/delete/{id}", savedAdmin.getAdminId())
                        .header("Authorization", superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isNoContent());
    }

    @Test
    public void testDeleteAdminById_Self_ShouldReturnForbidden() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.delete("/api/admin/delete/{id}", superAdminId)
                        .header("Authorization", superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isForbidden());
    }

    @Test
    public void testDeleteAdminById_AsRegularAdmin_ShouldReturnForbidden() throws Exception {
        Admin adminToDelete = AdminTestData.createAdmin("adminB");
        Admin savedAdmin = adminService.saveAdmin(adminToDelete);

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/admin/delete/{id}", savedAdmin.getAdminId())
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isForbidden());
    }

    @Test
    public void testAdminLogin_ValidCredentials_ShouldReturnOk() throws Exception {
        Admin admin = AdminTestData.createAdmin("adminB");
        adminService.saveAdmin(admin);

        LoginAdminDTO loginAdminDTO = new LoginAdminDTO();
        loginAdminDTO.setUsername(admin.getUsername());
        loginAdminDTO.setPassword(DEFAULT_PASSWORD);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginAdminDTO)))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.tokenDTO").exists())
                .andExpect(MockMvcResultMatchers.jsonPath("$.adminId").value(admin.getAdminId().toString()));
    }

    @Test
    public void testAdminLogin_WrongPassword_ShouldReturnBadRequest() throws Exception {
        Admin admin = AdminTestData.createAdmin("adminB");
        adminService.saveAdmin(admin);

        LoginAdminDTO loginAdminDTO = new LoginAdminDTO();
        loginAdminDTO.setUsername(admin.getUsername());
        loginAdminDTO.setPassword("WrongPass123!");

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginAdminDTO)))
                .andExpect(MockMvcResultMatchers.status().isBadRequest());
    }

    @Test
    public void testGetAllAdmins_AsAdmin_ShouldReturnOk() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/admin/get-all")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$[?(@.username=='superAdminA')]").exists())
                .andExpect(MockMvcResultMatchers.jsonPath("$[?(@.username=='adminA')]").exists());
    }

    @Test
    public void testRefreshToken_ValidToken_ShouldReturnNewToken() throws Exception {
        Admin admin = AdminTestData.createAdmin("adminB");
        adminService.saveAdmin(admin);

        LoginAdminDTO loginAdminDTO = new LoginAdminDTO();
        loginAdminDTO.setUsername(admin.getUsername());
        loginAdminDTO.setPassword(DEFAULT_PASSWORD);

        MvcResult loginResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginAdminDTO)))
                .andReturn();

        String response = loginResult.getResponse().getContentAsString();
        JsonNode jsonNode = objectMapper.readTree(response);
        String refreshToken = jsonNode.get("tokenDTO").get("refreshToken").asText();

        RefreshTokenDTO refreshTokenDTO = new RefreshTokenDTO();
        refreshTokenDTO.setRefreshToken(refreshToken);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/refresh-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshTokenDTO)))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.accessToken").exists())
                .andExpect(MockMvcResultMatchers.jsonPath("$.refreshToken").exists());
    }

    @Test
    public void testRefreshToken_InvalidToken_ShouldReturnBadRequest() throws Exception {
        RefreshTokenDTO refreshTokenDTO = new RefreshTokenDTO();
        refreshTokenDTO.setRefreshToken("invalid.token.here");

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/refresh-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshTokenDTO)))
                .andExpect(MockMvcResultMatchers.status().isUnauthorized());
    }

    @Test
    public void testAdminLogout_ValidRequest_ShouldReturnOk() throws Exception {
        Admin admin = AdminTestData.createAdmin("adminB");
        adminService.saveAdmin(admin);

        LoginAdminDTO loginAdminDTO = new LoginAdminDTO();
        loginAdminDTO.setUsername(admin.getUsername());
        loginAdminDTO.setPassword(DEFAULT_PASSWORD);

        MvcResult loginResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginAdminDTO)))
                .andReturn();

        String response = loginResult.getResponse().getContentAsString();
        JsonNode jsonNode = objectMapper.readTree(response);
        String accessToken = jsonNode.get("tokenDTO").get("accessToken").asText();
        String refreshToken = jsonNode.get("tokenDTO").get("refreshToken").asText();

        AdminLogoutDTO adminLogoutDTO = new AdminLogoutDTO(admin.getUsername(), refreshToken);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/logout")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminLogoutDTO)))
                .andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    public void testAdminLogout_MissingRefresh_ShouldReturnUnauthorized() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/logout")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AdminLogoutDTO("adminA", null))))
                .andExpect(MockMvcResultMatchers.status().isUnauthorized());
    }

    @Test
    public void testAdminLogout_ThenRefresh_ShouldFail() throws Exception {
        Admin admin = AdminTestData.createAdmin("adminB");
        adminService.saveAdmin(admin);

        LoginAdminDTO loginAdminDTO = new LoginAdminDTO();
        loginAdminDTO.setUsername(admin.getUsername());
        loginAdminDTO.setPassword(DEFAULT_PASSWORD);

        MvcResult loginResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginAdminDTO)))
                .andReturn();

        JsonNode tokens = objectMapper.readTree(loginResult.getResponse().getContentAsString()).get("tokenDTO");
        String accessToken = tokens.get("accessToken").asText();
        String refreshToken = tokens.get("refreshToken").asText();

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/logout")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AdminLogoutDTO(admin.getUsername(), refreshToken))))
                .andExpect(MockMvcResultMatchers.status().isOk());

        RefreshTokenDTO refreshTokenDTO = new RefreshTokenDTO();
        refreshTokenDTO.setRefreshToken(refreshToken);
        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/refresh-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshTokenDTO)))
                .andExpect(MockMvcResultMatchers.status().isUnauthorized());
    }

    @Test
    public void testAdminLogout_ThenAccess_ShouldFail() throws Exception {
        Admin admin = AdminTestData.createAdmin("adminB");
        adminService.saveAdmin(admin);

        LoginAdminDTO loginAdminDTO = new LoginAdminDTO();
        loginAdminDTO.setUsername(admin.getUsername());
        loginAdminDTO.setPassword(DEFAULT_PASSWORD);

        MvcResult loginResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginAdminDTO)))
                .andReturn();

        JsonNode tokens = objectMapper.readTree(loginResult.getResponse().getContentAsString()).get("tokenDTO");
        String accessToken = tokens.get("accessToken").asText();
        String refreshToken = tokens.get("refreshToken").asText();

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/logout")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AdminLogoutDTO(admin.getUsername(), refreshToken))))
                .andExpect(MockMvcResultMatchers.status().isOk());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/admin/get-all")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(MockMvcResultMatchers.status().isUnauthorized());
    }

    @Test
    public void testAdminLogout_AlreadyLoggedOut_IsIdempotent() throws Exception {
        Admin admin = AdminTestData.createAdmin("adminB");
        adminService.saveAdmin(admin);

        LoginAdminDTO loginAdminDTO = new LoginAdminDTO();
        loginAdminDTO.setUsername(admin.getUsername());
        loginAdminDTO.setPassword(DEFAULT_PASSWORD);

        String token = obtainAdminToken(admin.getUsername(), DEFAULT_PASSWORD);
        MvcResult loginResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginAdminDTO)))
                .andReturn();

        String response = loginResult.getResponse().getContentAsString();
        JsonNode jsonNode = objectMapper.readTree(response);
        String refreshToken = jsonNode.get("tokenDTO").get("refreshToken").asText();

        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/logout")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AdminLogoutDTO(admin.getUsername(), refreshToken))))
                .andExpect(MockMvcResultMatchers.status().isOk());

        // Access was revoked; re-auth then idempotent refresh revoke still succeeds.
        String token2 = obtainAdminToken(admin.getUsername(), DEFAULT_PASSWORD);
        mockMvc.perform(MockMvcRequestBuilders.post("/api/admin/logout")
                        .header("Authorization", token2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AdminLogoutDTO(admin.getUsername(), refreshToken))))
                .andExpect(MockMvcResultMatchers.status().isOk());
    }
}
