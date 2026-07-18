package com.example.fauna.app.websocket_interceptors;

import com.example.fauna.app.service.contract.IAppConfigService;
import com.example.fauna._common.service.impl.JWTService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

import static com.example.fauna._common.constant.CommonConstants.AUTHORIZATION_HEADER;
import static com.example.fauna.app.constant.AppConstants.MAINTENANCE_BYPASS_ATTR;

@Component
@RequiredArgsConstructor
public class MaintenanceHandshakeInterceptor implements HandshakeInterceptor {

    private final IAppConfigService appConfigService;
    private final JWTService jwtService;

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        if (!appConfigService.isMaintenanceEnabled()) {
            return true;
        }

        String authorizationHeader = request.getHeaders().getFirst(AUTHORIZATION_HEADER);
        String token = jwtService.extractTokenFromHeader(authorizationHeader);
        if (token != null && jwtService.isValidAdminAccessToken(token)) {
            attributes.put(MAINTENANCE_BYPASS_ATTR, true);
            return true;
        }

        return false;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
        // no-op
    }
}
