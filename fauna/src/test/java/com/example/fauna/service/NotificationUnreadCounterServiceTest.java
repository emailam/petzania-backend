package com.example.fauna.service;

import com.example.fauna.TestDataUtil;
import com.example.fauna.model.entity.user_management.User;
import com.example.fauna.model.enumeration.NotificationStatus;
import com.example.fauna.model.enumeration.NotificationType;
import com.example.fauna.repository.notification.NotificationRepository;
import com.example.fauna.repository.user_management.UserRepository;
import com.example.fauna.service._impl.notification.NotificationUnreadCounterService;
import com.example.fauna.support.IntegrationTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.UUID;

import static com.example.fauna.constant.Constants.NOTIF_UNREAD_KEY_PREFIX;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

public class NotificationUnreadCounterServiceTest extends IntegrationTestBase {

    @Autowired
    private NotificationUnreadCounterService unreadCounter;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private UserRepository userRepository;

    private User user;
    private UUID userId;
    private String counterKey;

    @BeforeEach
    void setUpUser() {
        user = userRepository.save(TestDataUtil.createTestUser("counterUser"));
        userId = user.getUserId();
        counterKey = NOTIF_UNREAD_KEY_PREFIX + userId;
    }

    @Test
    void decrement_lowersCount() {
        redisTemplate.opsForValue().set(counterKey, "3");

        unreadCounter.decrement(userId);

        assertEquals("2", redisTemplate.opsForValue().get(counterKey));
        assertEquals(2, unreadCounter.getCount(userId));
    }

    @Test
    void decrement_noKeyIsNoOp() {
        assertFalse(Boolean.TRUE.equals(redisTemplate.hasKey(counterKey)));

        unreadCounter.decrement(userId);

        assertFalse(Boolean.TRUE.equals(redisTemplate.hasKey(counterKey)));
    }

    @Test
    void decrement_clampsToZeroWhenAlreadyZero() {
        redisTemplate.opsForValue().set(counterKey, "0");

        unreadCounter.decrement(userId);

        assertEquals("0", redisTemplate.opsForValue().get(counterKey));
        assertEquals(0, unreadCounter.getCount(userId));
    }

    @Test
    void increment_incrementsExistingKey() {
        redisTemplate.opsForValue().set(counterKey, "2");

        unreadCounter.increment(userId);

        assertEquals("3", redisTemplate.opsForValue().get(counterKey));
    }

    @Test
    void increment_whenKeyMissing_syncsFromDb() {
        notificationRepository.save(TestDataUtil.createTestNotification(
                userId, NotificationType.NEW_FOLLOWER, "n1", NotificationStatus.UNREAD, Instant.now()));
        notificationRepository.save(TestDataUtil.createTestNotification(
                userId, NotificationType.PET_POST_LIKED, "n2", NotificationStatus.UNREAD, Instant.now()));

        unreadCounter.increment(userId);

        assertEquals("2", redisTemplate.opsForValue().get(counterKey));
    }

    @Test
    void reset_setsCounterToZero() {
        redisTemplate.opsForValue().set(counterKey, "5");

        unreadCounter.reset(userId);

        assertEquals("0", redisTemplate.opsForValue().get(counterKey));
        assertEquals(0, unreadCounter.getCount(userId));
    }

    @Test
    void getCount_loadsFromDbWhenKeyMissing() {
        notificationRepository.save(TestDataUtil.createTestNotification(
                userId, NotificationType.NEW_FOLLOWER, "n1", NotificationStatus.UNREAD, Instant.now()));

        assertEquals(1, unreadCounter.getCount(userId));
        assertEquals("1", redisTemplate.opsForValue().get(counterKey));
    }
}
