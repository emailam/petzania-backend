package com.example.fauna.websocket;

import com.example.fauna.service.config.IAppConfigService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;

import java.util.HashMap;
import java.util.Map;

import static com.example.fauna.constant.Constants.MAINTENANCE_BYPASS_ATTR;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MaintenanceChannelInterceptorTest {

    @Mock
    private IAppConfigService appConfigService;

    @InjectMocks
    private MaintenanceChannelInterceptor interceptor;

    @Test
    void preSend_allowsWhenMaintenanceOff() {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(false);
        Message<byte[]> message = createStompMessage(new HashMap<>());

        Message<?> result = interceptor.preSend(message, mock(MessageChannel.class));

        assertNotNull(result);
    }

    @Test
    void preSend_blocksWhenMaintenanceOnWithoutBypass() {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        Message<byte[]> message = createStompMessage(new HashMap<>());

        Message<?> result = interceptor.preSend(message, mock(MessageChannel.class));

        assertNull(result);
    }

    @Test
    void preSend_allowsWhenMaintenanceBypassSet() {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        Map<String, Object> sessionAttributes = new HashMap<>();
        sessionAttributes.put(MAINTENANCE_BYPASS_ATTR, true);
        Message<byte[]> message = createStompMessage(sessionAttributes);

        Message<?> result = interceptor.preSend(message, mock(MessageChannel.class));

        assertNotNull(result);
    }

    @Test
    void preSend_allowsWhenAccessorMissing() {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], new org.springframework.messaging.MessageHeaders(Map.of()));

        Message<?> result = interceptor.preSend(message, mock(MessageChannel.class));

        assertNotNull(result);
    }

    @Test
    void preSend_blocksConnectFrameDuringMaintenanceWithoutBypass() {
        when(appConfigService.isMaintenanceEnabled()).thenReturn(true);
        Message<byte[]> message = createStompMessage(StompCommand.CONNECT, new HashMap<>());

        Message<?> result = interceptor.preSend(message, mock(MessageChannel.class));

        assertNull(result);
    }

    private Message<byte[]> createStompMessage(Map<String, Object> sessionAttributes) {
        return createStompMessage(StompCommand.SEND, sessionAttributes);
    }

    private Message<byte[]> createStompMessage(StompCommand command, Map<String, Object> sessionAttributes) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        accessor.setSessionAttributes(sessionAttributes);
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
