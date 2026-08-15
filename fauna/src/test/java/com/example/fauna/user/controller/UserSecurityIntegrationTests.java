package com.example.fauna.user.controller;

import com.example.fauna.admin.model.entity.Admin;
import com.example.fauna.admin.service.contract.IAdminService;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.dto.user.SystemBlockUserDTO;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.repository.UserRepository;
import com.example.fauna.user.service.contract.IUserService;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Exercises the REAL security filter chain (JWT parsing + RBAC) for user endpoints.
 *
 * <p>The primary {@code UserControllerIntegrationTests} runs with {@code addFilters = false}, so
 * authentication, role checks, and the JWT filter are never exercised there. This class fills that
 * gap and guards the deployment-critical auth boundary.
 */
public class UserSecurityIntegrationTests extends IntegrationTestBase {

    @Autowired private IUserService userService;
    @Autowired private IAdminService adminService;
    @Autowired private UserRepository userRepository;

    private User createVerifiedUser(String username) {
        return userService.saveUser(TestDataUtil.createTestUser(username));
    }

    @Test
    void protectedEndpoint_withoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/user/auth/users"))
                .andExpect(status().isUnauthorized());
    }

    // Regression guard for the JWTFilter fix: a garbage token must not surface as a 500.
    @Test
    void malformedBearerToken_returns401_notServerError() throws Exception {
        mockMvc.perform(get("/api/user/auth/users")
                        .header("Authorization", "Bearer not-a-real-jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void user_canListUsers_withValidToken() throws Exception {
        User u = createVerifiedUser("listuser");
        String token = obtainAccessToken(u.getEmail(), DEFAULT_PASSWORD);
        mockMvc.perform(get("/api/user/auth/users").header("Authorization", token))
                .andExpect(status().is2xxSuccessful());
    }

    @Test
    void regularUser_cannotBlock_returns403() throws Exception {
        User actor = createVerifiedUser("blockactor");
        User target = createVerifiedUser("blocktarget");
        String token = obtainAccessToken(actor.getEmail(), DEFAULT_PASSWORD);

        SystemBlockUserDTO dto = new SystemBlockUserDTO();
        dto.setEmail(target.getEmail());
        mockMvc.perform(post("/api/user/auth/block")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isForbidden());
    }

    @Test
    void regularUser_cannotDeleteAll_returns403() throws Exception {
        User actor = createVerifiedUser("delallactor");
        String token = obtainAccessToken(actor.getEmail(), DEFAULT_PASSWORD);
        mockMvc.perform(delete("/api/user/auth/delete-all").header("Authorization", token))
                .andExpect(status().isForbidden());
    }

    @Test
    void admin_canBlockUser_andUserIsBlocked() throws Exception {
        Admin admin = TestDataUtil.createAdmin("secadmin");
        adminService.saveAdmin(admin);
        String adminToken = obtainAdminToken(admin.getUsername(), DEFAULT_PASSWORD);
        User target = createVerifiedUser("blocktarget2");

        SystemBlockUserDTO dto = new SystemBlockUserDTO();
        dto.setEmail(target.getEmail());
        mockMvc.perform(post("/api/user/auth/block")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk());

        assertTrue(userRepository.findByEmailIgnoreCase(target.getEmail()).orElseThrow().isBlocked());
    }

    @Test
    void blockedUser_reusingExistingAccessToken_returns401() throws Exception {
        Admin admin = TestDataUtil.createAdmin("tokenBlockAdmin");
        adminService.saveAdmin(admin);
        String adminToken = obtainAdminToken(admin.getUsername(), DEFAULT_PASSWORD);

        User target = createVerifiedUser("tokenBlockTarget");
        String existingToken = obtainAccessToken(target.getEmail(), DEFAULT_PASSWORD);

        SystemBlockUserDTO dto = new SystemBlockUserDTO();
        dto.setEmail(target.getEmail());
        mockMvc.perform(post("/api/user/auth/block")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/user/auth/users")
                        .header("Authorization", existingToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void user_refreshToken_returnsNewAccessToken() throws Exception {
        User u = createVerifiedUser("refreshuser");
        String loginPayload = objectMapper.writeValueAsString(Map.of(
                "email", u.getEmail(), "password", DEFAULT_PASSWORD));
        MvcResult login = mockMvc.perform(post("/api/user/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(loginPayload))
                .andExpect(status().isOk()).andReturn();
        JsonNode node = objectMapper.readTree(login.getResponse().getContentAsString());
        String refreshToken = node.get("tokenDTO").get("refreshToken").asText();

        mockMvc.perform(post("/api/user/auth/refresh-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists());
    }

    @Test
    void refreshToken_cannotAccessProtectedApi() throws Exception {
        User u = createVerifiedUser("refasaccess");
        String loginPayload = objectMapper.writeValueAsString(Map.of(
                "email", u.getEmail(), "password", DEFAULT_PASSWORD));
        MvcResult login = mockMvc.perform(post("/api/user/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(loginPayload))
                .andExpect(status().isOk()).andReturn();
        String refreshToken = objectMapper.readTree(login.getResponse().getContentAsString())
                .get("tokenDTO").get("refreshToken").asText();

        mockMvc.perform(get("/api/user/auth/users")
                        .header("Authorization", "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized());
    }
}
