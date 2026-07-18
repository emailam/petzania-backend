package com.example.fauna.app.websocket_interceptors;

import com.example.fauna._common.service.impl.JWTService;
import com.example.fauna.app.service.contract.IAppConfigService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.HashMap;
import java.util.Map;

import static com.example.fauna.app.constant.AppConstants.MAINTENANCE_BYPASS_ATTR;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class MaintenanceHandshakeInterceptorTest {

    @Mock
    private IAppConfigService appConfigService;

    @Mock
    private JWTService jwtService;

    private MaintenanceHandshakeInterceptor interceptor;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        interceptor = new MaintenanceHandshakeInterceptor(appConfigService, jwtService);
    }

    @Test
    void beforeHandshake_allowsWhenMaintenanceOff() {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(false);

        Map<String, Object> attributes = new HashMap<>();
        boolean allowed = interceptor.beforeHandshake(servletRequest(null), servletResponse(), null, attributes);

        assertTrue(allowed);
        assertNull(attributes.get(MAINTENANCE_BYPASS_ATTR));
    }

    @Test
    void beforeHandshake_rejectsWhenMaintenanceOnWithoutToken() {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        when(jwtService.extractTokenFromHeader(null)).thenReturn(null);

        boolean allowed = interceptor.beforeHandshake(servletRequest(null), servletResponse(), null, new HashMap<>());

        assertFalse(allowed);
    }

    @Test
    void beforeHandshake_allowsAdminDuringMaintenanceAndMarksBypass() {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        when(jwtService.extractTokenFromHeader("Bearer admin-token")).thenReturn("admin-token");
        when(jwtService.isValidAdminAccessToken("admin-token")).thenReturn(true);

        Map<String, Object> attributes = new HashMap<>();
        boolean allowed = interceptor.beforeHandshake(
                servletRequest("Bearer admin-token"), servletResponse(), null, attributes);

        assertTrue(allowed);
        assertTrue((Boolean) attributes.get(MAINTENANCE_BYPASS_ATTR));
    }

    @Test
    void beforeHandshake_rejectsNonAdminTokenDuringMaintenance() {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        when(jwtService.extractTokenFromHeader("Bearer user-token")).thenReturn("user-token");
        when(jwtService.isValidAdminAccessToken("user-token")).thenReturn(false);

        Map<String, Object> attributes = new HashMap<>();
        boolean allowed = interceptor.beforeHandshake(
                servletRequest("Bearer user-token"), servletResponse(), null, attributes);

        assertFalse(allowed);
        assertNull(attributes.get(MAINTENANCE_BYPASS_ATTR));
    }

    private ServerHttpRequest servletRequest(String authorizationHeader) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/ws/chat");
        if (authorizationHeader != null) {
            request.addHeader(HttpHeaders.AUTHORIZATION, authorizationHeader);
        }
        return new ServletServerHttpRequest(request);
    }

    private ServerHttpResponse servletResponse() {
        return new ServletServerHttpResponse(new MockHttpServletResponse());
    }
}
