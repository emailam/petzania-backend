package com.example.fauna._common.service.impl;

import com.example.fauna._common.model.entity.RevokedToken;
import com.example.fauna._common.model.enums.RevokedTokenType;
import com.example.fauna._common.repository.RevokedTokenRepository;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.dto.login.LogoutDTO;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.service.contract.IUserService;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Date;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class RefreshTokenServiceIntegrationTest extends IntegrationTestBase {

    @Autowired
    private RefreshTokenService refreshTokenService;

    @Autowired
    private RevokedTokenRepository revokedTokenRepository;

    @Autowired
    private IUserService userService;

    @Test
    void isTokenRevoked_cachesResultAfterDbLookup() {
        String token = "revoked-integration-token";
        RevokedToken revoked = new RevokedToken();
        revoked.setToken(token);
        revoked.setTokenType(RevokedTokenType.REFRESH);
        revoked.setExpirationTime(new Date(System.currentTimeMillis() + 86_400_000L));
        revokedTokenRepository.save(revoked);

        assertTrue(refreshTokenService.isTokenRevoked(token));

        revokedTokenRepository.deleteAll();
        assertTrue(refreshTokenService.isTokenRevoked(token));
    }

    @Test
    void isTokenRevoked_returnsFalseWhenTokenNotRevoked() {
        assertFalse(refreshTokenService.isTokenRevoked("never-revoked-token"));
    }

    @Test
    void logout_revokesAccessToken_andStoresType() throws Exception {
        User user = userService.saveUser(TestDataUtil.createTestUser("revokedAccessUser"));
        String accessToken = obtainAccessToken(user.getEmail(), DEFAULT_PASSWORD);
        String rawAccess = accessToken.startsWith("Bearer ") ? accessToken.substring(7) : accessToken;
        String refreshToken = obtainRefreshToken(user.getEmail(), DEFAULT_PASSWORD);

        LogoutDTO logoutDTO = new LogoutDTO(user.getEmail(), refreshToken);
        mockMvc.perform(post("/api/user/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(logoutDTO))
                        .header("Authorization", accessToken))
                .andExpect(status().isOk());

        assertTrue(refreshTokenService.isTokenRevoked(rawAccess));
        assertTrue(refreshTokenService.isTokenRevoked(refreshToken));
        assertEquals(RevokedTokenType.ACCESS,
                revokedTokenRepository.findByToken(rawAccess).orElseThrow().getTokenType());
        assertEquals(RevokedTokenType.REFRESH,
                revokedTokenRepository.findByToken(refreshToken).orElseThrow().getTokenType());

        mockMvc.perform(get("/api/user/auth/{id}", user.getUserId())
                        .header("Authorization", accessToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refreshToken_cannotAccessProtectedApi_evenIfRevoked() throws Exception {
        User user = userService.saveUser(TestDataUtil.createTestUser("revokedJwtUser"));
        String accessToken = obtainAccessToken(user.getEmail(), DEFAULT_PASSWORD);
        String refreshToken = obtainRefreshToken(user.getEmail(), DEFAULT_PASSWORD);

        LogoutDTO logoutDTO = new LogoutDTO(user.getEmail(), refreshToken);
        mockMvc.perform(post("/api/user/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(logoutDTO))
                        .header("Authorization", accessToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/user/auth/{id}", user.getUserId())
                        .header("Authorization", "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized());
    }

    private String obtainRefreshToken(String email, String password) throws Exception {
        String loginPayload = objectMapper.writeValueAsString(Map.of(
                "email", email,
                "password", password
        ));

        MvcResult result = mockMvc.perform(post("/api/user/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode jsonNode = objectMapper.readTree(result.getResponse().getContentAsString());
        return jsonNode.get("tokenDTO").get("refreshToken").asText();
    }
}
