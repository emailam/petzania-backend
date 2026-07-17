package com.example.fauna.notification.service;

import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.model.dto.NotificationEventDTO;
import com.example.fauna.notification.model.enums.NotificationType;
import com.example.fauna.notification.repository.NotificationRepository;
import com.example.fauna.notification.service.contract.INotificationConversionService;
import com.example.fauna.notification.service.contract.INotificationWebSocketService;
import com.example.fauna.user.UserRepository;
import com.example.fauna.user.IUserConversionService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationSendingService {

    private final NotificationRepository notificationRepository;
    private final INotificationWebSocketService webSocketService;
    private final INotificationConversionService notificationConversionService;
    private final UserRepository userRepository;
    private final NotificationUnreadCounterService unreadCounter;

    @Transactional
    public void sendNotification(NotificationEventDTO event) {
        try {
            if (event.getType() == NotificationType.PET_POST_DELETED) {
                notificationRepository.deleteByEntityId(event.getEntityId());
                log.info("Deleted notifications for event {}", event);
                return;
            }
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

                Notification savedNotification = notificationRepository.save(notification);

                unreadCounter.increment(event.getRecipientId());

                webSocketService.sendNotificationToUser(event.getRecipientId(), notificationConversionService.toNotificationDTO(savedNotification));

                log.info("Received new notification: {}", savedNotification);
                log.info("Notification processed successfully with ID: {}", savedNotification.getNotificationId());
            }
        } catch (Exception ex) {
            log.error("Error processing notification event: {}", event, ex);
        }
    }
}
