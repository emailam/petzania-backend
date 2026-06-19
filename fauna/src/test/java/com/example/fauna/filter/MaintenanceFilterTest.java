package com.example.fauna.filter;

import com.example.fauna.TestDataUtil;
import com.example.fauna.model.entity.principal.AdminPrincipal;
import com.example.fauna.model.entity.principal.UserPrincipal;
import com.example.fauna.model.entity.user_management.Admin;
import com.example.fauna.model.entity.user_management.User;
import com.example.fauna.service.config.IAppConfigService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MaintenanceFilterTest {

    private static final String MAINTENANCE_MESSAGE = "Scheduled maintenance in progress";

    @Mock
    private IAppConfigService appConfigService;

    @Mock
    private FilterChain filterChain;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MaintenanceFilter filter;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        filter = new MaintenanceFilter(appConfigService, objectMapper);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void passesThroughWhenMaintenanceDisabled() throws Exception {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(false);
        MockHttpServletRequest request = request("GET", "/api/user/auth/login");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verify(appConfigService, never()).getMaintenanceMessage();
    }

    @Test
    void allowlistsGetStatusDuringMaintenance() throws Exception {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        MockHttpServletRequest request = request("GET", "/api/status");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void allowlistsAdminLoginDuringMaintenance() throws Exception {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        MockHttpServletRequest request = request("POST", "/api/admin/login");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void allowlistsAdminRefreshTokenDuringMaintenance() throws Exception {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        MockHttpServletRequest request = request("POST", "/api/admin/refresh-token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void blocksUnauthenticatedRequestsDuringMaintenance() throws Exception {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        when(appConfigService.getMaintenanceMessage()).thenReturn(MAINTENANCE_MESSAGE);
        MockHttpServletRequest request = request("GET", "/api/user/auth/users");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain, never()).doFilter(request, response);
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(), response.getStatus());
        assertEquals(MediaType.APPLICATION_JSON_VALUE, response.getContentType());

        JsonNode body = objectMapper.readTree(response.getContentAsString());
        assertEquals(503, body.get("status").asInt());
        assertEquals("Service Unavailable", body.get("error").asText());
        assertEquals(MAINTENANCE_MESSAGE, body.get("message").asText());
    }

    @Test
    void blocksAuthenticatedUserDuringMaintenance() throws Exception {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        when(appConfigService.getMaintenanceMessage()).thenReturn(MAINTENANCE_MESSAGE);

        User user = TestDataUtil.createTestUser("filterUser");
        user.setUserId(UUID.randomUUID());
        setAuthenticatedUser(user);

        MockHttpServletRequest request = request("GET", "/api/user/auth/" + user.getUserId());
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain, never()).doFilter(request, response);
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(), response.getStatus());
    }

    @Test
    void blocksUserLoginDuringMaintenance() throws Exception {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        when(appConfigService.getMaintenanceMessage()).thenReturn(MAINTENANCE_MESSAGE);
        MockHttpServletRequest request = request("POST", "/api/user/auth/login");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain, never()).doFilter(request, response);
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(), response.getStatus());
    }

    @Test
    void allowsAuthenticatedAdminDuringMaintenance() throws Exception {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        Admin admin = TestDataUtil.createSuperAdmin("filterAdmin");
        setAuthenticatedAdmin(admin);

        MockHttpServletRequest request = request("GET", "/api/admin/config/maintenance");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void doesNotAllowlistNonExactPaths() throws Exception {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        when(appConfigService.getMaintenanceMessage()).thenReturn(MAINTENANCE_MESSAGE);

        MockHttpServletRequest request = request("GET", "/api/status/");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain, never()).doFilter(request, response);
        assertTrue(response.getStatus() >= 400);
    }

    private MockHttpServletRequest request(String method, String path) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRequestURI(path);
        return request;
    }

    private void setAuthenticatedUser(User user) {
        UserPrincipal principal = new UserPrincipal(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );
    }

    private void setAuthenticatedAdmin(Admin admin) {
        AdminPrincipal principal = new AdminPrincipal(admin);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );
    }
}
