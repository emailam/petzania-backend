package com.example.registrationmodule.integration.support;

import io.restassured.module.mockmvc.response.MockMvcResponse;
import io.restassured.response.Response;

public final class JwtTokenExtractor {
    private JwtTokenExtractor() {
    }

    public static String extractAccessToken(Response response) {
        return response.jsonPath().getString("tokenDTO.accessToken");
    }

    public static String extractAccessToken(MockMvcResponse response) {
        return response.jsonPath().getString("tokenDTO.accessToken");
    }

    public static String extractRefreshToken(Response response) {
        return response.jsonPath().getString("tokenDTO.refreshToken");
    }

    public static String extractRefreshToken(MockMvcResponse response) {
        return response.jsonPath().getString("tokenDTO.refreshToken");
    }

    public static String extractUserId(Response response) {
        return response.jsonPath().getString("userId");
    }

    public static String extractUserId(MockMvcResponse response) {
        return response.jsonPath().getString("userId");
    }
}
