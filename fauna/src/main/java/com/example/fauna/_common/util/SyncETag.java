package com.example.fauna._common.util;

import java.time.Instant;
import java.util.UUID;

/**
 * Builds a cheap ETag fingerprint for the REST sync endpoints from
 * (userId, hasNew, maxUpdatedAt). Two polls that hash to the same value are
 * guaranteed to carry identical deltas, so the controller can answer 304.
 */
public final class SyncETag {

    private SyncETag() {
    }

    public static String of(UUID userId, boolean hasNew, Instant maxUpdatedAt) {
        long ts = maxUpdatedAt == null ? 0L : maxUpdatedAt.toEpochMilli();
        return "\"" + userId + '-' + (hasNew ? 1 : 0) + '-' + ts + "\"";
    }
}
