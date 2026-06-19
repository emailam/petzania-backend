package com.example.fauna.service._impl.user_management;

import com.example.fauna.service.user_management.IPresenceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.UUID;

import static com.example.fauna.constant.Constants.PRESENCE_TOUCH_KEY_PREFIX;
import static com.example.fauna.constant.Constants.PRESENCE_TOUCH_THROTTLE_SECONDS;
import static com.example.fauna.constant.Constants.PRESENCE_TTL_SECONDS;
import static com.example.fauna.constant.Constants.PRESENCE_USER_KEY_PREFIX;

@Service
@Slf4j
@RequiredArgsConstructor
public class PresenceService implements IPresenceService {
    private final RedisTemplate<String, String> redisTemplate;

    @Override
    public void touch(UUID userId) {
        String presenceKey = PRESENCE_USER_KEY_PREFIX + userId;
        String throttleKey = PRESENCE_TOUCH_KEY_PREFIX + userId;

        if (redisTemplate.hasKey(throttleKey)) {
            if (redisTemplate.hasKey(presenceKey)) {
                redisTemplate.expire(presenceKey, Duration.ofSeconds(PRESENCE_TTL_SECONDS));
            } else {
                redisTemplate.opsForValue().set(presenceKey, "1", Duration.ofSeconds(PRESENCE_TTL_SECONDS));
            }
            return;
        }

        redisTemplate.opsForValue().set(presenceKey, "1", Duration.ofSeconds(PRESENCE_TTL_SECONDS));
        redisTemplate.opsForValue().set(throttleKey, "1", Duration.ofSeconds(PRESENCE_TOUCH_THROTTLE_SECONDS));
    }

    @Override
    public boolean isOnline(UUID userId) {
        return redisTemplate.hasKey(PRESENCE_USER_KEY_PREFIX + userId);
    }

    @Override
    public void clear(UUID userId) {
        redisTemplate.delete(PRESENCE_USER_KEY_PREFIX + userId);
        redisTemplate.delete(PRESENCE_TOUCH_KEY_PREFIX + userId);
    }
}
