package com.example.fauna.notification.util;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NotificationPayloadUtilTest {

    @Test
    void asUuid_acceptsUuidAndString() {
        UUID id = UUID.randomUUID();
        assertEquals(id, NotificationPayloadUtil.asUuid(id));
        assertEquals(id, NotificationPayloadUtil.asUuid(id.toString()));
        assertNull(NotificationPayloadUtil.asUuid(null));
        assertNull(NotificationPayloadUtil.asUuid(""));
        assertNull(NotificationPayloadUtil.asUuid("   "));
        assertThrows(IllegalArgumentException.class, () -> NotificationPayloadUtil.asUuid("not-a-uuid"));
    }

    @Test
    void readUuid_fromPayload() {
        UUID id = UUID.randomUUID();
        assertEquals(id, NotificationPayloadUtil.readUuid(Map.of("k", id.toString()), "k"));
        assertEquals(id, NotificationPayloadUtil.readUuid(Map.of("k", id), "k"));
        assertNull(NotificationPayloadUtil.readUuid(null, "k"));
        assertNull(NotificationPayloadUtil.readUuid(Map.of(), "k"));
        assertNull(NotificationPayloadUtil.readUuid(Map.of("k", "  "), "k"));
    }
}
