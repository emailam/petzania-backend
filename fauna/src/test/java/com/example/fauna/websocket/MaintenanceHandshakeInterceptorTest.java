package com.example.fauna.websocket;

import com.example.fauna.model.dto.config.MaintenanceConfigValue;
import com.example.fauna.model.entity.user_management.Admin;
import com.example.fauna.service._impl.user_management.JWTService;
import com.example.fauna.service.config.IAppConfigService;
import com.example.fauna.service.user_management.IAdminService;
import com.example.fauna.service.user_management.IUserService;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.TestDataUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static com.example.fauna.constant.Constants.MAINTENANCE_BYPASS_ATTR;
import static com.example.fauna.constant.Constants.MAINTENANCE_CONFIG_KEY;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class MaintenanceHandshakeInterceptorTest extends IntegrationTestBase {

    @Autowired
    private MaintenanceHandshakeInterceptor interceptor;

    @Autowired
    private IAppConfigService appConfigService;

    @Autowired
    private JWTService jwtService;

    @Autowired
    private IAdminService adminService;

    @Autowired
    private IUserService userService;

    private String adminAccessToken;

    @BeforeEach
    void setUpHandshakeTests() throws Exception {
        appConfigService.updateConfig(
                MAINTENANCE_CONFIG_KEY,
                objectMapper.valueToTree(new MaintenanceConfigValue(false, "Down for maintenance")),
                null
        );
        Admin admin = TestDataUtil.createSuperAdmin("wsMaintSuperAdmin");
        adminService.saveAdmin(admin);
        adminAccessToken = obtainAdminToken(admin.getUsername(), DEFAULT_PASSWORD)
                .replace("Bearer ", "");
    }

    @Test
    void beforeHandshake_allowsWhenMaintenanceOff() {
        boolean allowed = interceptor.beforeHandshake(
                servletRequest(null),
                servletResponse(),
                null,
                new HashMap<>()
        );

        assertTrue(allowed);
    }

    @Test
    void beforeHandshake_rejectsWhenMaintenanceOnWithoutAdminToken() {
        appConfigService.updateConfig(
                MAINTENANCE_CONFIG_KEY,
                objectMapper.valueToTree(new MaintenanceConfigValue(true, "Down for maintenance")),
                UUID.randomUUID()
        );

        boolean allowed = interceptor.beforeHandshake(
                servletRequest(null),
                servletResponse(),
                null,
                new HashMap<>()
        );

        assertFalse(allowed);
    }

    @Test
    void beforeHandshake_allowsAdminDuringMaintenance() {
        appConfigService.updateConfig(
                MAINTENANCE_CONFIG_KEY,
                objectMapper.valueToTree(new MaintenanceConfigValue(true, "Down for maintenance")),
                UUID.randomUUID()
        );

        Map<String, Object> attributes = new HashMap<>();
        boolean allowed = interceptor.beforeHandshake(
                servletRequest("Bearer " + adminAccessToken),
                servletResponse(),
                null,
                attributes
        );

        assertTrue(allowed);
        assertTrue((Boolean) attributes.get(MAINTENANCE_BYPASS_ATTR));
        assertTrue(jwtService.isValidAdminAccessToken(adminAccessToken));
    }

    @Test
    void beforeHandshake_rejectsUserTokenDuringMaintenance() throws Exception {
        var user = userService.saveUser(TestDataUtil.createTestUser("wsMaintUser"));
        String userToken = obtainAccessToken(user.getEmail(), DEFAULT_PASSWORD).replace("Bearer ", "");

        appConfigService.updateConfig(
                MAINTENANCE_CONFIG_KEY,
                objectMapper.valueToTree(new MaintenanceConfigValue(true, "Down for maintenance")),
                UUID.randomUUID()
        );

        boolean allowed = interceptor.beforeHandshake(
                servletRequest("Bearer " + userToken),
                servletResponse(),
                null,
                new HashMap<>()
        );

        assertFalse(allowed);
    }

    @Test
    void beforeHandshake_rejectsInvalidAdminTokenDuringMaintenance() {
        appConfigService.updateConfig(
                MAINTENANCE_CONFIG_KEY,
                objectMapper.valueToTree(new MaintenanceConfigValue(true, "Down for maintenance")),
                UUID.randomUUID()
        );

        boolean allowed = interceptor.beforeHandshake(
                servletRequest("Bearer not-a-valid-token"),
                servletResponse(),
                null,
                new HashMap<>()
        );

        assertFalse(allowed);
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
