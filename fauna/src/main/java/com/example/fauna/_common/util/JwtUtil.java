package com.example.fauna._common.util;

import com.example.fauna._common.service.impl.JWTService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import static com.example.fauna._common.constant.CommonConstants.*;

@Component
@RequiredArgsConstructor
public class JwtUtil {

    private final JWTService jwtService;

    public String getUserIdentifierFromRequest(HttpServletRequest request) {
        String authHeader = request.getHeader(AUTHORIZATION_HEADER);

        if (authHeader == null || !authHeader.startsWith(STARTING_WITH_STRING)) {
            return ANONYMOUS;
        }

        try {
            String token = authHeader.substring(START_INDEX);
            return jwtService.extractEmail(token); // Email is the user identifier
        } catch (Exception e) {
            return ANONYMOUS;
        }
    }
}
