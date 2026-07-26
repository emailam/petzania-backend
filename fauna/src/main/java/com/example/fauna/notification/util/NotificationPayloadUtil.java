package com.example.fauna.notification.util;

import java.util.Map;
import java.util.UUID;

public final class NotificationPayloadUtil {

    private NotificationPayloadUtil() {
    }

    public static UUID asUuid(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof UUID uuid) {
            return uuid;
        }
        if (value instanceof String s && !s.isBlank()) {
            return UUID.fromString(s);
        }
        return null;
    }

    public static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    public static UUID readUuid(Map<String, Object> payload, String key) {
        if (payload == null) {
            return null;
        }
        return asUuid(payload.get(key));
    }

    public static String readString(Map<String, Object> payload, String key) {
        if (payload == null) {
            return null;
        }
        return asString(payload.get(key));
    }
}
