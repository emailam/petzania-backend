package com.example.fauna._common.service;

import java.util.UUID;

public interface IPresenceService {
    void touch(UUID userId);

    boolean isOnline(UUID userId);

    void clear(UUID userId);
}
