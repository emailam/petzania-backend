package com.example.fauna._common.service.impl;

import com.example.fauna.admin.model.misc.AdminPrincipal;
import com.example.fauna.user.model.misc.UserPrincipal;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.security.Key;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static com.example.fauna._common.constant.CommonConstants.JWT_TYP_ACCESS;
import static com.example.fauna._common.constant.CommonConstants.JWT_TYP_CLAIM;
import static com.example.fauna._common.constant.CommonConstants.JWT_TYP_REFRESH;
import static com.example.fauna._common.constant.CommonConstants.ROLE_ADMIN;
import static com.example.fauna._common.constant.CommonConstants.ROLE_SUPER_ADMIN;
import static com.example.fauna._common.constant.CommonConstants.ROLE_USER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Security-critical coverage for {@link JWTService}: minting, claim extraction,
 * principal binding, expiry, and rejection of forged / malformed tokens.
 */
class JWTServiceTest {

    private static final String SECRET_KEY_BASE64 = "4ioX3ogCr4GAZ9gB99txf1LyhqVOmTJ8RsL9hyJzZXQ=";
    private static final String OTHER_SECRET_BASE64 = "dGVzdC1zZWNyZXQta2V5LXRoYXQtaXMtbG9uZy1lbm91Z2ghIQ==";
    private static final long ACCESS_TTL_MS = 60_000L;
    private static final long REFRESH_TTL_MS = 86_400_000L;

    private JWTService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JWTService();
        ReflectionTestUtils.setField(jwtService, "secretKey", SECRET_KEY_BASE64);
        ReflectionTestUtils.setField(jwtService, "ACCESS_TOKEN_EXPIRATION", ACCESS_TTL_MS);
        ReflectionTestUtils.setField(jwtService, "REFRESH_TOKEN_EXPIRATION", REFRESH_TTL_MS);
    }

    private String tokenSignedWithServiceKey(Map<String, Object> claims, String subject, long validityMillis) {
        return Jwts.builder()
                .setClaims(claims)
                .setSubject(subject)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + validityMillis))
                .signWith(jwtService.getKey(), SignatureAlgorithm.HS256)
                .compact();
    }

    private String tokenSignedWithOtherSecret(Map<String, Object> claims, String subject, long validityMillis) {
        Key otherKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(OTHER_SECRET_BASE64));
        return Jwts.builder()
                .setClaims(claims)
                .setSubject(subject)
                .setExpiration(new Date(System.currentTimeMillis() + validityMillis))
                .signWith(otherKey, SignatureAlgorithm.HS256)
                .compact();
    }

    private static UserPrincipal userPrincipal(String email) {
        UserPrincipal principal = mock(UserPrincipal.class);
        when(principal.getEmail()).thenReturn(email);
        return principal;
    }

    private static AdminPrincipal adminPrincipal(String username) {
        AdminPrincipal principal = mock(AdminPrincipal.class);
        when(principal.getUsername()).thenReturn(username);
        return principal;
    }

    @Nested
    @DisplayName("Token minting")
    class Minting {

        @Test
        void accessToken_embedsSubjectRoleTypJtiAndAccessTtl() {
            long before = System.currentTimeMillis();
            String token = jwtService.generateAccessToken("user@x.com", ROLE_USER);
            long after = System.currentTimeMillis();

            assertEquals("user@x.com", jwtService.extractEmail(token));
            assertEquals(ROLE_USER, jwtService.extractRole(token));
            assertEquals(JWT_TYP_ACCESS, jwtService.extractTyp(token));
            assertTrue(jwtService.isAccessToken(token));
            assertFalse(jwtService.isRefreshToken(token));

            String jti = Jwts.parserBuilder()
                    .setSigningKey(jwtService.getKey())
                    .build()
                    .parseClaimsJws(token)
                    .getBody()
                    .get("jti", String.class);
            assertNotNull(jti);
            assertDoesNotThrowUuid(jti);

            Date exp = jwtService.extractExpiration(token);
            assertTrue(exp.getTime() >= before + ACCESS_TTL_MS - 2_000);
            assertTrue(exp.getTime() <= after + ACCESS_TTL_MS + 2_000);
        }

        @Test
        void refreshToken_embedsRefreshTypAndLongerTtl() {
            long before = System.currentTimeMillis();
            String token = jwtService.generateRefreshToken("user@x.com", ROLE_USER);

            assertEquals(JWT_TYP_REFRESH, jwtService.extractTyp(token));
            assertTrue(jwtService.isRefreshToken(token));
            assertFalse(jwtService.isAccessToken(token));

            Date exp = jwtService.extractExpiration(token);
            assertTrue(exp.getTime() >= before + REFRESH_TTL_MS - 2_000);
        }

        @Test
        void successiveTokens_haveDistinctJti() {
            String a = jwtService.generateAccessToken("user@x.com", ROLE_USER);
            String b = jwtService.generateAccessToken("user@x.com", ROLE_USER);
            assertNotEquals(a, b);

            String jtiA = Jwts.parserBuilder().setSigningKey(jwtService.getKey()).build()
                    .parseClaimsJws(a).getBody().get("jti", String.class);
            String jtiB = Jwts.parserBuilder().setSigningKey(jwtService.getKey()).build()
                    .parseClaimsJws(b).getBody().get("jti", String.class);
            assertNotEquals(jtiA, jtiB);
        }

        @Test
        void adminAccessToken_carriesAdminRole() {
            String token = jwtService.generateAccessToken("superadmin", ROLE_SUPER_ADMIN);
            assertEquals(ROLE_SUPER_ADMIN, jwtService.extractRole(token));
            assertEquals("superadmin", jwtService.extractEmail(token));
        }
    }

    @Nested
    @DisplayName("Claim extraction")
    class Extraction {

        @Test
        void extractEmail_andRole_fromSignedToken() {
            Map<String, Object> claims = new HashMap<>();
            claims.put("role", ROLE_USER);
            String token = tokenSignedWithServiceKey(claims, "user@example.com", 10_000);

            assertEquals("user@example.com", jwtService.extractEmail(token));
            assertEquals(ROLE_USER, jwtService.extractRole(token));
        }

        @Test
        void extractEmail_rejectsMalformedToken() {
            assertThrows(JwtException.class, () -> jwtService.extractEmail("not-a-jwt"));
        }

        @Test
        void extractRole_rejectsTamperedSignature() {
            String token = jwtService.generateAccessToken("user@x.com", ROLE_USER);
            String tampered = token.substring(0, token.length() - 4) + "dead";

            assertThrows(JwtException.class, () -> jwtService.extractRole(tampered));
        }

        @Test
        void extractEmail_rejectsTokenSignedWithDifferentSecret() {
            Map<String, Object> claims = Map.of("role", ROLE_USER);
            String forged = tokenSignedWithOtherSecret(claims, "user@x.com", 10_000);

            assertThrows(SignatureException.class, () -> jwtService.extractEmail(forged));
        }
    }

    @Nested
    @DisplayName("Principal validation")
    class PrincipalValidation {

        @Test
        void validateTokenForUser_acceptsMatchingEmail() {
            String token = jwtService.generateAccessToken("user@example.com", ROLE_USER);
            assertTrue(jwtService.validateTokenForUser(token, userPrincipal("user@example.com")));
        }

        @Test
        void validateTokenForUser_rejectsWrongEmail() {
            String token = jwtService.generateAccessToken("user@example.com", ROLE_USER);
            assertFalse(jwtService.validateTokenForUser(token, userPrincipal("other@example.com")));
        }

        @Test
        void validateTokenForUser_isCaseSensitiveOnEmail() {
            String token = jwtService.generateAccessToken("user@example.com", ROLE_USER);
            assertFalse(jwtService.validateTokenForUser(token, userPrincipal("User@Example.com")));
        }

        @Test
        void validateTokenForAdmin_acceptsMatchingUsername() {
            String token = jwtService.generateAccessToken("admin1", ROLE_ADMIN);
            assertTrue(jwtService.validateTokenForAdmin(token, adminPrincipal("admin1")));
        }

        @Test
        void validateTokenForAdmin_rejectsWrongUsername() {
            String token = jwtService.generateAccessToken("admin1", ROLE_ADMIN);
            assertFalse(jwtService.validateTokenForAdmin(token, adminPrincipal("admin2")));
        }

        @Test
        void validateTokenForUser_onExpiredToken_throwsExpiredJwtException() {
            String expired = tokenSignedWithServiceKey(new HashMap<>(), "user@expired.com", -1_000);
            UserPrincipal principal = userPrincipal("user@expired.com");

            ExpiredJwtException ex = assertThrows(ExpiredJwtException.class,
                    () -> jwtService.validateTokenForUser(expired, principal));
            assertInstanceOf(ExpiredJwtException.class, ex);
        }

        @Test
        void validateTokenForAdmin_onExpiredToken_throwsExpiredJwtException() {
            String expired = tokenSignedWithServiceKey(new HashMap<>(), "admin1", -1_000);

            assertThrows(ExpiredJwtException.class,
                    () -> jwtService.validateTokenForAdmin(expired, adminPrincipal("admin1")));
        }
    }

    @Nested
    @DisplayName("Expiry")
    class Expiry {

        @Test
        void isTokenExpired_trueForPastExp() {
            String token = tokenSignedWithServiceKey(new HashMap<>(), "user@expired.com", -1_000);
            assertTrue(jwtService.isTokenExpired(token));
        }

        @Test
        void isTokenExpired_falseForFreshToken() {
            String token = jwtService.generateAccessToken("user@x.com", ROLE_USER);
            assertFalse(jwtService.isTokenExpired(token));
        }

        @Test
        void extractExpiration_returnsClaimDate() {
            long before = System.currentTimeMillis();
            String token = jwtService.generateAccessToken("user@x.com", ROLE_USER);
            Date exp = jwtService.extractExpiration(token);
            assertTrue(exp.after(new Date(before)));
        }
    }

    @Nested
    @DisplayName("Access vs refresh typ")
    class TokenTyp {

        @Test
        void isAccessToken_falseForRefreshAndGarbage() {
            assertFalse(jwtService.isAccessToken(jwtService.generateRefreshToken("u@x.com", ROLE_USER)));
            assertFalse(jwtService.isAccessToken("garbage"));
            assertFalse(jwtService.isAccessToken(""));
        }

        @Test
        void isRefreshToken_falseForAccessAndGarbage() {
            assertFalse(jwtService.isRefreshToken(jwtService.generateAccessToken("u@x.com", ROLE_USER)));
            assertFalse(jwtService.isRefreshToken("not.a.token"));
        }

        @Test
        void tokenWithoutTypClaim_isNeitherAccessNorRefresh() {
            String token = tokenSignedWithServiceKey(new HashMap<>(), "u@x.com", 10_000);
            assertFalse(jwtService.isAccessToken(token));
            assertFalse(jwtService.isRefreshToken(token));
        }

        @Test
        void extractTyp_readsClaim() {
            Map<String, Object> claims = new HashMap<>();
            claims.put(JWT_TYP_CLAIM, JWT_TYP_ACCESS);
            String token = tokenSignedWithServiceKey(claims, "u@x.com", 10_000);
            assertEquals(JWT_TYP_ACCESS, jwtService.extractTyp(token));
        }
    }

    @Nested
    @DisplayName("Authorization header")
    class AuthHeader {

        @Test
        void extractTokenFromHeader_stripsBearerPrefix() {
            assertEquals("abc.def.ghi", jwtService.extractTokenFromHeader("Bearer abc.def.ghi"));
        }

        @Test
        void extractTokenFromHeader_nullOrNonBearer_returnsNull() {
            assertNull(jwtService.extractTokenFromHeader(null));
            assertNull(jwtService.extractTokenFromHeader(""));
            assertNull(jwtService.extractTokenFromHeader("abc.def.ghi"));
            assertNull(jwtService.extractTokenFromHeader("Basic abc"));
            assertNull(jwtService.extractTokenFromHeader("bearer lowercase-not-accepted"));
        }
    }

    @Nested
    @DisplayName("Admin access token helper")
    class AdminAccessHelper {

        @Test
        void acceptsAdminAndSuperAdminRoles() {
            assertTrue(jwtService.isValidAdminAccessToken(
                    jwtService.generateAccessToken("a", ROLE_ADMIN)));
            assertTrue(jwtService.isValidAdminAccessToken(
                    jwtService.generateAccessToken("s", ROLE_SUPER_ADMIN)));
        }

        @Test
        void rejectsUserRole() {
            assertFalse(jwtService.isValidAdminAccessToken(
                    jwtService.generateAccessToken("u", ROLE_USER)));
        }

        @Test
        void rejectsExpiredAdminToken() {
            Map<String, Object> claims = new HashMap<>();
            claims.put("role", ROLE_ADMIN);
            String expired = tokenSignedWithServiceKey(claims, "a", -1_000);
            assertFalse(jwtService.isValidAdminAccessToken(expired));
        }

        @Test
        void rejectsMalformedToken() {
            assertFalse(jwtService.isValidAdminAccessToken("not-a-token"));
        }

        @Test
        void rejectsForgedSignature() {
            Map<String, Object> claims = Map.of("role", ROLE_ADMIN);
            String forged = tokenSignedWithOtherSecret(claims, "a", 10_000);
            assertFalse(jwtService.isValidAdminAccessToken(forged));
        }
    }

    private static void assertDoesNotThrowUuid(String value) {
        assertNotNull(UUID.fromString(value));
    }
}
