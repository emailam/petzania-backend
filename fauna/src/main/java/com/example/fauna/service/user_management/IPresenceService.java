package com.example.fauna.service.user_management;

import java.util.UUID;

public interface IPresenceService {
    void touch(UUID userId);

    boolean isOnline(UUID userId);

    void clear(UUID userId);
}
