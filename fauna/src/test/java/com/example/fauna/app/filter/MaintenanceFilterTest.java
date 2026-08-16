package com.example.fauna.app.filter;

import com.example.fauna.admin.model.entity.Admin;
import com.example.fauna.app.service.contract.IAppConfigService;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import static com.example.fauna._common.constant.CommonConstants.ROLE_USER;
import static org.junit.jupiter.api.Assertions.assertEquals;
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

    @Test
    void passesThroughWhenMaintenanceDisabled() throws Exception {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(false);
        MockHttpServletRequest request = request("GET", "/api/user/auth/suggested");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verify(appConfigService, never()).getMaintenanceMessage();
    }

    @Test
    void allowlistsGetConfigDuringMaintenance() throws Exception {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        MockHttpServletRequest request = request("GET", "/api/config/maintenance");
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
        MockHttpServletRequest request = request("GET", "/api/user/auth/suggested");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain, never()).doFilter(request, response);
        assertMaintenanceResponse(response);
    }

    @Test
    void blocksAuthenticatedUserDuringMaintenance() throws Exception {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        when(appConfigService.getMaintenanceMessage()).thenReturn(MAINTENANCE_MESSAGE);
        setAuthenticatedUser(TestDataUtil.createTestUser("maintUser"));

        MockHttpServletRequest request = request("GET", "/api/pet/get-all");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain, never()).doFilter(request, response);
        assertMaintenanceResponse(response);
    }

    @Test
    void blocksAdminApiWhenNotAuthenticatedDuringMaintenance() throws Exception {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        when(appConfigService.getMaintenanceMessage()).thenReturn(MAINTENANCE_MESSAGE);

        MockHttpServletRequest request = request("GET", "/api/admin/get-all");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain, never()).doFilter(request, response);
        assertMaintenanceResponse(response);
    }

    @Test
    void blocksUserLoginDuringMaintenance() throws Exception {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        when(appConfigService.getMaintenanceMessage()).thenReturn(MAINTENANCE_MESSAGE);

        MockHttpServletRequest request = request("POST", "/api/user/auth/login");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain, never()).doFilter(request, response);
        assertMaintenanceResponse(response);
    }

    @Test
    void allowsAuthenticatedAdminDuringMaintenance() throws Exception {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        Admin admin = TestDataUtil.createSuperAdmin("filterAdmin");
        setAuthenticatedAdmin(admin);

        MockHttpServletRequest request = request("GET", "/api/admin/get-all");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void allowsRegularAdminDuringMaintenance() throws Exception {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        setAuthenticatedAdmin(TestDataUtil.createAdmin("regularAdmin"));

        MockHttpServletRequest request = request("GET", "/api/admin/get-all");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void doesNotAllowlistConfigPutDuringMaintenance() throws Exception {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        when(appConfigService.getMaintenanceMessage()).thenReturn(MAINTENANCE_MESSAGE);

        MockHttpServletRequest request = request("PUT", "/api/config/maintenance");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain, never()).doFilter(request, response);
        assertMaintenanceResponse(response);
    }

    @Test
    void allowsConfigPutWhenSuperAdminAuthenticated() throws Exception {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        setAuthenticatedAdmin(TestDataUtil.createSuperAdmin("configAdmin"));

        MockHttpServletRequest request = request("PUT", "/api/config/maintenance");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    private void assertMaintenanceResponse(MockHttpServletResponse response) throws Exception {
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(), response.getStatus());
        assertEquals(MediaType.APPLICATION_JSON_VALUE, response.getContentType());

        JsonNode body = objectMapper.readTree(response.getContentAsString());
        assertEquals(503, body.get("status").asInt());
        assertEquals("Service Unavailable", body.get("error").asText());
        assertEquals(MAINTENANCE_MESSAGE, body.get("message").asText());
    }

    private MockHttpServletRequest request(String method, String path) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRequestURI(path);
        return request;
    }

    private void setAuthenticatedAdmin(Admin admin) {
        var principal = new com.example.fauna.admin.model.misc.AdminPrincipal(admin);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private void setAuthenticatedUser(User user) {
        UserPrincipal principal = new UserPrincipal(user);
        principal.setGrantedAuthority(new SimpleGrantedAuthority(ROLE_USER));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
