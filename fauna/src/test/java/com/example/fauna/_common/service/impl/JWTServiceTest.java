package com.example.fauna._common.service.impl;

import com.example.fauna.admin.model.misc.AdminPrincipal;
import com.example.fauna.user.model.misc.UserPrincipal;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JWTServiceTest {

    private JWTService jwtService;
    private final String secretKeyBase64 = "4ioX3ogCr4GAZ9gB99txf1LyhqVOmTJ8RsL9hyJzZXQ="; // fake secret key

    @BeforeEach
    void setUp() {
        jwtService = new JWTService();
        ReflectionTestUtils.setField(jwtService, "secretKey", secretKeyBase64);
        ReflectionTestUtils.setField(jwtService, "ACCESS_TOKEN_EXPIRATION", 60_000L);
        ReflectionTestUtils.setField(jwtService, "REFRESH_TOKEN_EXPIRATION", 86_400_000L);
    }

    private String generateToken(Map<String, Object> claims, String subject, long validityMillis) {
        return Jwts.builder()
                .setClaims(claims)
                .setSubject(subject)
                .setExpiration(new Date(System.currentTimeMillis() + validityMillis))
                .signWith(jwtService.getKey(), SignatureAlgorithm.HS256)
                .compact();
    }

    @Test
    void shouldExtractEmail() {
        String subject = "user@example.com";
        String token = generateToken(new HashMap<>(), subject, 10000);

        assertEquals(subject, jwtService.extractEmail(token));
    }

    @Test
    void shouldExtractRole() {
        Map<String, Object> claims = new HashMap<>();
        claims.put("role", "ROLE_USER");
        String token = generateToken(claims, "user@example.com", 10000);

        assertEquals("ROLE_USER", jwtService.extractRole(token));
    }

    @Test
    void shouldValidateTokenForUser() {
        String subject = "user@example.com";
        String token = generateToken(new HashMap<>(), subject, 10000);
        UserPrincipal mockPrincipal = mock(UserPrincipal.class);
        when(mockPrincipal.getEmail()).thenReturn(subject);

        assertTrue(jwtService.validateTokenForUser(token, mockPrincipal));
    }

    @Test
    void shouldNotValidateTokenWithWrongUser() {
        String subject = "user@example.com";
        String token = generateToken(new HashMap<>(), subject, 10000);
        UserPrincipal mockPrincipal = mock(UserPrincipal.class);
        when(mockPrincipal.getEmail()).thenReturn("wrong@example.com");

        assertFalse(jwtService.validateTokenForUser(token, mockPrincipal));
    }

    @Test
    void shouldValidateTokenForAdmin() {
        String subject = "admin@x.com";
        String token = generateToken(new HashMap<>(), subject, 10000);
        AdminPrincipal mockAdmin = mock(AdminPrincipal.class);
        when(mockAdmin.getUsername()).thenReturn(subject);

        assertTrue(jwtService.validateTokenForAdmin(token, mockAdmin));
    }

    @Test
    void shouldDetectExpiredToken() {
        String token = generateToken(new HashMap<>(), "user@expired.com", -1000); // already expired

        assertTrue(jwtService.isTokenExpired(token));
    }

    @Test
    void shouldExtractTokenFromHeader() {
        assertEquals("abc.def.ghi", jwtService.extractTokenFromHeader("Bearer abc.def.ghi"));
    }

    @Test
    void shouldReturnNullWhenHeaderNotBearer() {
        assertEquals(null, jwtService.extractTokenFromHeader("abc.def.ghi"));
    }

    @Test
    void shouldAcceptAdminAccessToken() {
        Map<String, Object> claims = new HashMap<>();
        claims.put("role", "ROLE_ADMIN");
        String token = generateToken(claims, "admin@x.com", 10000);

        assertTrue(jwtService.isValidAdminAccessToken(token));
    }

    @Test
    void shouldRejectUserRoleAsAdminAccessToken() {
        Map<String, Object> claims = new HashMap<>();
        claims.put("role", "ROLE_USER");
        String token = generateToken(claims, "user@x.com", 10000);

        assertFalse(jwtService.isValidAdminAccessToken(token));
    }

    @Test
    void accessToken_hasAccessTyp() {
        String token = jwtService.generateAccessToken("user@x.com", "ROLE_USER");
        assertTrue(jwtService.isAccessToken(token));
        assertEquals("access", jwtService.extractTyp(token));
    }

    @Test
    void refreshToken_isNotAccessToken() {
        String token = jwtService.generateRefreshToken("user@x.com", "ROLE_USER");
        assertFalse(jwtService.isAccessToken(token));
        assertTrue(jwtService.isRefreshToken(token));
        assertEquals("refresh", jwtService.extractTyp(token));
    }
}
