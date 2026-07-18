package com.example.fauna.app.websocket_interceptors;

import com.example.fauna.app.service.contract.IAppConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import java.util.Map;

import static com.example.fauna.app.constant.AppConstants.MAINTENANCE_BYPASS_ATTR;

@Component
@RequiredArgsConstructor
public class MaintenanceChannelInterceptor implements ChannelInterceptor {

    private final IAppConfigService appConfigService;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        if (!appConfigService.isMaintenanceEnabled()) {
            return message;
        }

        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            return message;
        }

        Map<String, Object> sessionAttributes = accessor.getSessionAttributes();
        if (sessionAttributes != null && Boolean.TRUE.equals(sessionAttributes.get(MAINTENANCE_BYPASS_ATTR))) {
            return message;
        }

        return null;
    }
}
