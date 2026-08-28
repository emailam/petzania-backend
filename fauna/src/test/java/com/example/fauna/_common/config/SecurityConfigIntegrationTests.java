package com.example.fauna._common.config;

import com.example.fauna.admin.service.contract.IAdminService;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.service.contract.IUserService;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import java.util.List;
import java.util.stream.Stream;

import static com.example.fauna._common.constant.CommonConstants.REQUEST_ID_HEADER;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Locks {@link SecurityConfig} contracts: anonymous entry point (401), permitAll vs RBAC
 * matcher order, CSRF off, CORS, and filter wiring.
 *
 * <p>RBAC cases use {@code user(...).roles(...)} so failures map to authorizeHttpRequests,
 * not JWT minting. One real-JWT smoke test keeps the filter chain honest.
 */
class SecurityConfigIntegrationTests extends IntegrationTestBase {

    private static final String ALLOWED_ORIGIN = "https://localhost:5173";
    private static final String DISALLOWED_ORIGIN = "https://evil.example";

    @Autowired
    private CorsConfigurationSource corsConfigurationSource;

    @Autowired
    private IUserService userService;

    @Autowired
    private IAdminService adminService;

    @Nested
    @DisplayName("Anonymous access")
    class AnonymousAccess {

        @ParameterizedTest(name = "{0} → 401")
        @ValueSource(strings = {
                "/api/partner/feed",
                "/api/activities/feed",
                "/api/activities/my-activities",
                "/api/user/auth/suggested",
                "/api/admin/get-all",
                "/api/payment/create",
                "/api/payment/refund",
                "/api/notifications",
                "/api/friends/get-blocked-users",
                "/api/cloud/files"
        })
        void protectedPath_withoutAuth_returns401(String path) throws Exception {
            mockMvc.perform(get(path))
                    .andExpect(status().isUnauthorized());
        }

        @ParameterizedTest(name = "{0} {1} is reachable without auth")
        @MethodSource("com.example.fauna._common.config.SecurityConfigIntegrationTests#permitAllEndpoints")
        void permitAll_withoutAuth_isNotBlockedBySecurity(HttpMethod method, String path) throws Exception {
            mockMvc.perform(request(method, path)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(clearedSecurityFilterChain());
        }

        @Test
        void missingAuth_uses401Not403() throws Exception {
            // Guards the HttpStatusEntryPoint(UNAUTHORIZED) comment in SecurityConfig.
            mockMvc.perform(get("/api/user/auth/suggested"))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("RBAC matcher matrix")
    class RbacMatrix {

        @ParameterizedTest(name = "{0} {1} as {2} → {3}")
        @MethodSource("com.example.fauna._common.config.SecurityConfigIntegrationTests#rbacCases")
        void roleAccess(HttpMethod method, String path, String role, ExpectedSecurity expected) throws Exception {
            var requestBuilder = request(method, path)
                    .with(user("sec-tester").roles(role))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{}");

            if (expected == ExpectedSecurity.ALLOWED) {
                mockMvc.perform(requestBuilder).andExpect(clearedSecurityFilterChain());
            } else {
                mockMvc.perform(requestBuilder).andExpect(status().isForbidden());
            }
        }
    }

    @Nested
    @DisplayName("CSRF / CORS / wiring")
    class Wiring {

        @Test
        void csrfDisabled_postWithoutCsrfToken_notForbidden() throws Exception {
            mockMvc.perform(post("/api/user/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"x@y.com\",\"password\":\"nope\"}"))
                    .andExpect(status().isUnauthorized()) // bad credentials from controller, not CSRF 403
                    .andExpect(result -> assertTrue(
                            result.getResponse().getStatus() != 403,
                            "CSRF must stay disabled for JWT API"));
        }

        @Test
        void corsPreflight_fromAllowedOrigin_exposesHeaders() throws Exception {
            mockMvc.perform(options("/api/user/auth/suggested")
                            .header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ALLOWED_ORIGIN))
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
        }

        @Test
        void corsPreflight_fromDisallowedOrigin_doesNotReflectOrigin() throws Exception {
            mockMvc.perform(options("/api/user/auth/suggested")
                            .header(HttpHeaders.ORIGIN, DISALLOWED_ORIGIN)
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                    .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
        }

        @Test
        void corsConfigurationSource_matchesSecurityConfig() {
            HttpServletRequest request = new MockHttpServletRequest("GET", "/api/partner/feed");
            CorsConfiguration config = corsConfigurationSource.getCorsConfiguration(request);

            assertNotNull(config);
            assertEquals(List.of(ALLOWED_ORIGIN), config.getAllowedOrigins());
            assertEquals(Boolean.TRUE, config.getAllowCredentials());
            assertTrue(config.getAllowedMethods().containsAll(
                    List.of("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH")));
            assertEquals(List.of("*"), config.getAllowedHeaders());
        }

        @Test
        void requestIdFilter_isWired_echoesHeader() throws Exception {
            mockMvc.perform(get("/api/config/maintenance")
                            .header(REQUEST_ID_HEADER, "sec-config-req-1"))
                    .andExpect(clearedSecurityFilterChain())
                    .andExpect(header().string(REQUEST_ID_HEADER, "sec-config-req-1"));
        }

        @Test
        void requestIdFilter_generatesHeaderWhenMissing() throws Exception {
            mockMvc.perform(get("/api/config/maintenance"))
                    .andExpect(clearedSecurityFilterChain())
                    .andExpect(header().string(REQUEST_ID_HEADER, containsString("-")));
        }
    }

    @Nested
    @DisplayName("Real JWT filter chain")
    class RealJwtChain {

        @Test
        void userJwt_canPassPartnerSecurityGate() throws Exception {
            var user = userService.saveUser(TestDataUtil.createTestUser("secjwtuser"));
            String token = obtainAccessToken(user.getEmail(), DEFAULT_PASSWORD);

            mockMvc.perform(get("/api/partner/feed").header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(clearedSecurityFilterChain());
        }

        @Test
        void userJwt_canPassSocialSecurityGate() throws Exception {
            var user = userService.saveUser(TestDataUtil.createTestUser("secsocialuser"));
            String token = obtainAccessToken(user.getEmail(), DEFAULT_PASSWORD);

            mockMvc.perform(get("/api/friends/get-number-of-following/{userId}", user.getUserId())
                            .header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(status().isOk());
        }

        @Test
        void adminJwt_canPassSocialSecurityGate() throws Exception {
            var target = userService.saveUser(TestDataUtil.createTestUser("secsocialtarget"));
            var admin = adminService.saveAdmin(TestDataUtil.createAdmin("secsocialadmin"));
            String token = obtainAdminToken(admin.getUsername(), DEFAULT_PASSWORD);

            mockMvc.perform(get("/api/friends/get-number-of-following/{userId}", target.getUserId())
                            .header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(status().isOk());
        }

        @Test
        void adminJwt_cannotAccessUserOnlyPartnerFeed() throws Exception {
            var admin = adminService.saveAdmin(TestDataUtil.createAdmin("secjwtadmin"));
            String token = obtainAdminToken(admin.getUsername(), DEFAULT_PASSWORD);

            mockMvc.perform(get("/api/partner/feed").header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(status().isForbidden());
        }

        @Test
        void superAdminJwt_canUpdateConfig() throws Exception {
            var superAdmin = adminService.saveAdmin(TestDataUtil.createSuperAdmin("secjwtsuper"));
            String token = obtainAdminToken(superAdmin.getUsername(), DEFAULT_PASSWORD);

            mockMvc.perform(put("/api/config/maintenance")
                            .header(HttpHeaders.AUTHORIZATION, token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"enabled\":false,\"message\":\"ok\"}"))
                    .andExpect(clearedSecurityFilterChain());
        }

        @Test
        void adminJwt_cannotUpdateConfig() throws Exception {
            var admin = adminService.saveAdmin(TestDataUtil.createAdmin("secjwtcfgadmin"));
            String token = obtainAdminToken(admin.getUsername(), DEFAULT_PASSWORD);

            mockMvc.perform(put("/api/config/maintenance")
                            .header(HttpHeaders.AUTHORIZATION, token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"enabled\":false,\"message\":\"ok\"}"))
                    .andExpect(status().isForbidden());
        }
    }

    static Stream<Arguments> permitAllEndpoints() {
        return Stream.of(
                arguments(HttpMethod.GET, "/api/config/maintenance"),
                arguments(HttpMethod.GET, "/swagger-ui.html"),
                arguments(HttpMethod.GET, "/swagger-ui/index.html"),
                arguments(HttpMethod.GET, "/v3/api-docs"),
                arguments(HttpMethod.GET, "/v3/api-docs/swagger-config"),
                arguments(HttpMethod.GET, "/api/user/auth/username-exists?username=freeuser"),
                arguments(HttpMethod.POST, "/api/user/auth/signup"),
                arguments(HttpMethod.POST, "/api/user/auth/login"),
                arguments(HttpMethod.POST, "/api/user/auth/refresh-token"),
                arguments(HttpMethod.PUT, "/api/user/auth/verify"),
                arguments(HttpMethod.PUT, "/api/user/auth/send-reset-password-otp"),
                arguments(HttpMethod.PUT, "/api/user/auth/verify-reset-otp"),
                arguments(HttpMethod.PUT, "/api/user/auth/reset-password"),
                arguments(HttpMethod.POST, "/api/user/auth/resend-otp"),
                arguments(HttpMethod.POST, "/api/admin/login"),
                arguments(HttpMethod.POST, "/api/admin/refresh-token"),
                arguments(HttpMethod.POST, "/api/admin")
        );
    }

    static Stream<Arguments> rbacCases() {
        return Stream.of(
                // partner / activities — USER only
                arguments(HttpMethod.GET, "/api/partner/feed", "USER", ExpectedSecurity.ALLOWED),
                arguments(HttpMethod.GET, "/api/partner/feed", "ADMIN", ExpectedSecurity.FORBIDDEN),
                arguments(HttpMethod.GET, "/api/partner/feed", "SUPER_ADMIN", ExpectedSecurity.FORBIDDEN),
                arguments(HttpMethod.GET, "/api/activities/feed", "USER", ExpectedSecurity.ALLOWED),
                arguments(HttpMethod.GET, "/api/activities/feed", "ADMIN", ExpectedSecurity.FORBIDDEN),
                arguments(HttpMethod.GET, "/api/activities/my-activities", "USER", ExpectedSecurity.ALLOWED),
                arguments(HttpMethod.GET, "/api/activities/my-activities", "ADMIN", ExpectedSecurity.FORBIDDEN),

                // payment — create USER, refund admin*, other authenticated
                arguments(HttpMethod.POST, "/api/payment/create", "USER", ExpectedSecurity.ALLOWED),
                arguments(HttpMethod.POST, "/api/payment/create", "ADMIN", ExpectedSecurity.FORBIDDEN),
                arguments(HttpMethod.POST, "/api/payment/refund", "USER", ExpectedSecurity.FORBIDDEN),
                arguments(HttpMethod.POST, "/api/payment/refund", "ADMIN", ExpectedSecurity.ALLOWED),
                arguments(HttpMethod.POST, "/api/payment/refund", "SUPER_ADMIN", ExpectedSecurity.ALLOWED),
                arguments(HttpMethod.GET, "/api/payment/status", "USER", ExpectedSecurity.ALLOWED),
                arguments(HttpMethod.GET, "/api/payment/status", "ADMIN", ExpectedSecurity.ALLOWED),

                // admin create/delete — SUPER_ADMIN only
                // (delete allow path covered with real JWT in AdminControllerIntegrationTests;
                //  mock user is not AdminPrincipal)
                arguments(HttpMethod.POST, "/api/admin/create", "ADMIN", ExpectedSecurity.FORBIDDEN),
                arguments(HttpMethod.POST, "/api/admin/create", "SUPER_ADMIN", ExpectedSecurity.ALLOWED),
                arguments(HttpMethod.POST, "/api/admin/create", "USER", ExpectedSecurity.FORBIDDEN),
                arguments(HttpMethod.DELETE, "/api/admin/delete/00000000-0000-0000-0000-000000000001", "ADMIN", ExpectedSecurity.FORBIDDEN),
                arguments(HttpMethod.DELETE, "/api/admin/delete/00000000-0000-0000-0000-000000000001", "USER", ExpectedSecurity.FORBIDDEN),

                // config PUT — SUPER_ADMIN only (allow path covered with real JWT; mock user is not AdminPrincipal)
                arguments(HttpMethod.PUT, "/api/config/maintenance", "ADMIN", ExpectedSecurity.FORBIDDEN),
                arguments(HttpMethod.PUT, "/api/config/maintenance", "USER", ExpectedSecurity.FORBIDDEN),

                // user moderation — ADMIN / SUPER_ADMIN
                arguments(HttpMethod.POST, "/api/user/auth/block", "USER", ExpectedSecurity.FORBIDDEN),
                arguments(HttpMethod.POST, "/api/user/auth/block", "ADMIN", ExpectedSecurity.ALLOWED),
                arguments(HttpMethod.POST, "/api/user/auth/unblock", "SUPER_ADMIN", ExpectedSecurity.ALLOWED),
                // regular authenticated user endpoints
                arguments(HttpMethod.GET, "/api/user/auth/suggested", "USER", ExpectedSecurity.ALLOWED),
                arguments(HttpMethod.GET, "/api/user/auth/suggested", "ADMIN", ExpectedSecurity.ALLOWED),
                arguments(HttpMethod.DELETE, "/api/user/auth/delete", "USER", ExpectedSecurity.ALLOWED),

                // admin area
                arguments(HttpMethod.GET, "/api/admin/get-all", "ADMIN", ExpectedSecurity.ALLOWED),
                arguments(HttpMethod.GET, "/api/admin/get-all", "SUPER_ADMIN", ExpectedSecurity.ALLOWED),
                arguments(HttpMethod.GET, "/api/admin/get-all", "USER", ExpectedSecurity.FORBIDDEN),

                // anyRequest authenticated — any role OK
                arguments(HttpMethod.GET, "/api/notifications", "USER", ExpectedSecurity.ALLOWED),
                arguments(HttpMethod.GET, "/api/notifications", "ADMIN", ExpectedSecurity.ALLOWED)
        );
    }

    /**
     * {@code HttpStatusEntryPoint} answers with an empty 401. Controllers/advice often return
     * JSON 401 for business failures — those still mean the security chain let the request through.
     */
    private static ResultMatcher clearedSecurityFilterChain() {
        return result -> {
            int status = result.getResponse().getStatus();
            String body = result.getResponse().getContentAsString();
            boolean springSecurityUnauthorized = status == 401 && (body == null || body.isBlank());
            assertTrue(!springSecurityUnauthorized && status != 403,
                    () -> "blocked by Spring Security: HTTP " + status + " body=" + body);
        };
    }

    private enum ExpectedSecurity {
        ALLOWED,
        FORBIDDEN
    }
}
