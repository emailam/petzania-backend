package com.example.fauna.controller;

import com.example.fauna.TestDataUtil;
import com.example.fauna.model.dto.other.LogoutDTO;
import com.example.fauna.model.entity.user_management.User;
import com.example.fauna.service.user_management.IUserService;
import com.example.fauna.support.IntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

import java.util.Map;

import static com.example.fauna.constant.Constants.PRESENCE_USER_KEY_PREFIX;

public class PresenceIntegrationTests extends IntegrationTestBase {

    @Autowired
    private IUserService userService;

    @Test
    void authenticatedRequest_showsUserOnline() throws Exception {
        User user = userService.saveUser(TestDataUtil.createTestUser("presenceUserA"));
        String token = obtainAccessToken(user.getEmail(), DEFAULT_PASSWORD);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/user/auth/{userId}", user.getUserId())
                        .header("Authorization", token))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.online").value(true));
    }

    @Test
    void clearedPresenceKey_showsUserOffline() throws Exception {
        User userA = userService.saveUser(TestDataUtil.createTestUser("presenceUserB"));
        User userB = userService.saveUser(TestDataUtil.createTestUser("presenceUserB2"));
        String tokenA = obtainAccessToken(userA.getEmail(), DEFAULT_PASSWORD);
        String tokenB = obtainAccessToken(userB.getEmail(), DEFAULT_PASSWORD);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/user/auth/{userId}", userA.getUserId())
                        .header("Authorization", tokenA))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.online").value(true));

        redisTemplate.delete(PRESENCE_USER_KEY_PREFIX + userA.getUserId());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/user/auth/{userId}", userA.getUserId())
                        .header("Authorization", tokenB))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.online").value(false));
    }

    @Test
    void userWithNoActivity_showsOffline() throws Exception {
        User userA = userService.saveUser(TestDataUtil.createTestUser("presenceUserC"));
        User userB = userService.saveUser(TestDataUtil.createTestUser("presenceUserC2"));
        String tokenB = obtainAccessToken(userB.getEmail(), DEFAULT_PASSWORD);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/user/auth/{userId}", userA.getUserId())
                        .header("Authorization", tokenB))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.online").value(false));
    }

    @Test
    void logout_clearsOnlineImmediately() throws Exception {
        User user = userService.saveUser(TestDataUtil.createTestUser("presenceUserD"));
        User viewer = userService.saveUser(TestDataUtil.createTestUser("presenceUserD2"));
        String token = obtainAccessToken(user.getEmail(), DEFAULT_PASSWORD);
        String viewerToken = obtainAccessToken(viewer.getEmail(), DEFAULT_PASSWORD);
        String refreshToken = obtainRefreshToken(user.getEmail(), DEFAULT_PASSWORD);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/user/auth/{userId}", user.getUserId())
                        .header("Authorization", token))
                .andExpect(MockMvcResultMatchers.jsonPath("$.online").value(true));

        LogoutDTO logoutDTO = new LogoutDTO(user.getEmail(), refreshToken);
        mockMvc.perform(MockMvcRequestBuilders.post("/api/user/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(logoutDTO))
                        .header("Authorization", token))
                .andExpect(MockMvcResultMatchers.status().isOk());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/user/auth/{userId}", user.getUserId())
                        .header("Authorization", viewerToken))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.online").value(false));
    }

    @Test
    void otherUserCanSeeOnlineStatus() throws Exception {
        User userA = userService.saveUser(TestDataUtil.createTestUser("presenceUserE"));
        User userB = userService.saveUser(TestDataUtil.createTestUser("presenceUserF"));
        String tokenA = obtainAccessToken(userA.getEmail(), DEFAULT_PASSWORD);
        String tokenB = obtainAccessToken(userB.getEmail(), DEFAULT_PASSWORD);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/user/auth/{userId}", userA.getUserId())
                        .header("Authorization", tokenA))
                .andExpect(MockMvcResultMatchers.status().isOk());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/user/auth/{userId}", userA.getUserId())
                        .header("Authorization", tokenB))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.online").value(true));
    }

    @Test
    void activeUserStaysOnlineWhileThrottled() throws Exception {
        User user = userService.saveUser(TestDataUtil.createTestUser("presenceUserG"));
        String token = obtainAccessToken(user.getEmail(), DEFAULT_PASSWORD);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/user/auth/{userId}", user.getUserId())
                        .header("Authorization", token))
                .andExpect(MockMvcResultMatchers.jsonPath("$.online").value(true));

        redisTemplate.delete(PRESENCE_USER_KEY_PREFIX + user.getUserId());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/user/auth/{userId}", user.getUserId())
                        .header("Authorization", token))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.online").value(true));
    }

    private String obtainRefreshToken(String email, String password) throws Exception {
        String loginPayload = objectMapper.writeValueAsString(Map.of(
                "email", email,
                "password", password
        ));

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders
                        .post("/api/user/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn();

        JsonNode jsonNode = objectMapper.readTree(result.getResponse().getContentAsString());
        return jsonNode.get("tokenDTO").get("refreshToken").asText();
    }
}
