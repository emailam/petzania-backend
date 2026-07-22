package com.example.fauna.notification.service.impl;

import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.model.dto.NotificationEventDTO;
import com.example.fauna.notification.model.enums.NotificationType;
import com.example.fauna.notification.repository.NotificationRepository;
import com.example.fauna.user.repository.UserRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationSendingService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final NotificationUnreadCounterService unreadCounter;

    @Transactional
    public void sendNotification(NotificationEventDTO event) {
        try {
            if (event.getInitiatorId() == event.getRecipientId()) {
                return;
            }
            if (userRepository.existsById(event.getRecipientId()) && userRepository.existsById(event.getInitiatorId())) {
                Notification notification = Notification.builder()
                        .recipientId(event.getRecipientId())
                        .initiatorId(event.getInitiatorId())
                        .entityId(event.getEntityId())
                        .type(event.getType())
                        .message(event.getMessage())
                        .build();

                notificationRepository.save(notification);

                unreadCounter.increment(event.getRecipientId());
            }
        } catch (Exception ex) {
            log.error("notification failed", ex);
        }
    }
}
