package com.example.fauna.notification.service.impl;

import com.example.fauna.notification.model.enums.NotificationStatus;
import com.example.fauna.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.UUID;

import static com.example.fauna.notification.constant.NotificationConstants.NOTIF_UNREAD_KEY_PREFIX;

@Service
@RequiredArgsConstructor
public class NotificationUnreadCounterService {

    private final RedisTemplate<String, String> redisTemplate;
    private final NotificationRepository notificationRepository;

    public int getCount(UUID userId) {
        String key = key(userId);
        String value = redisTemplate.opsForValue().get(key);
        if (value != null) {
            return Integer.parseInt(value);
        }
        syncFromDb(userId);
        return Integer.parseInt(Objects.requireNonNull(redisTemplate.opsForValue().get(key)));
    }

    public void increment(UUID userId) {
        String key = key(userId);
        if (redisTemplate.hasKey(key)) {
            redisTemplate.opsForValue().increment(key);
        } else {
            syncFromDb(userId);
        }
    }

    public void decrement(UUID userId) {
        String key = key(userId);
        if (!redisTemplate.hasKey(key)) {
            return;
        }
        Long value = redisTemplate.opsForValue().decrement(key);
        if (value != null && value < 0) {
            redisTemplate.opsForValue().set(key, "0");
        }
    }

    public void reset(UUID userId) {
        redisTemplate.opsForValue().set(key(userId), "0");
    }

    private void syncFromDb(UUID userId) {
        int count = notificationRepository.countByRecipientIdAndStatus(userId, NotificationStatus.UNREAD);
        redisTemplate.opsForValue().set(key(userId), String.valueOf(count));
    }

    private static String key(UUID userId) {
        return NOTIF_UNREAD_KEY_PREFIX + userId;
    }
}
