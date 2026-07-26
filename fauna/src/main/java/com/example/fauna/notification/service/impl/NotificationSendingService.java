package com.example.fauna.notification.service.impl;

import com.example.fauna.notification.model.dto.NotificationEventDTO;
import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.repository.NotificationRepository;
import com.example.fauna.user.repository.UserRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationSendingService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    /**
     * Partner paths: notification must persist or the caller transaction fails.
     */
    @Transactional
    public void sendNotificationStrict(NotificationEventDTO event) {
        persist(event);
    }

    /**
     * Follow / activity reaction: main action may succeed even if notify fails.
     */
    @Transactional
    public void sendNotificationBestEffort(NotificationEventDTO event) {
        try {
            persist(event);
        } catch (Exception ex) {
            log.error("notification failed", ex);
        }
    }

    /** @deprecated use {@link #sendNotificationBestEffort} or {@link #sendNotificationStrict} */
    @Transactional
    public void sendNotification(NotificationEventDTO event) {
        sendNotificationBestEffort(event);
    }

    private void persist(NotificationEventDTO event) {
        if (event.getInitiatorId() != null && event.getInitiatorId().equals(event.getRecipientId())) {
            return;
        }
        if (!userRepository.existsById(event.getRecipientId()) || !userRepository.existsById(event.getInitiatorId())) {
            return;
        }
        notificationRepository.save(Notification.builder()
                .recipientId(event.getRecipientId())
                .initiatorId(event.getInitiatorId())
                .type(event.getType())
                .message(event.getMessage())
                .payload(event.getPayload() == null ? new HashMap<>() : new HashMap<>(event.getPayload()))
                .build());
    }
}
