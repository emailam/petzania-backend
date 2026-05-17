package com.example.registrationmodule.service._impl.notification;

import com.example.registrationmodule.model.entity.notification.Notification;
import com.example.registrationmodule.model.enumeration.NotificationType;
import com.example.registrationmodule.model.event.NotificationEvent;
import com.example.registrationmodule.repository.notification.NotificationRepository;
import com.example.registrationmodule.repository.user_management.UserRepository;
import com.example.registrationmodule.service.IDTOConversionService;
import com.example.registrationmodule.service.IWebSocketService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationSendingService {

    private final NotificationRepository notificationRepository;
    private final IWebSocketService webSocketService;
    private final IDTOConversionService dtoConversionService;
    private final UserRepository userRepository;

    @Transactional
    public void sendNotification(NotificationEvent event) {
        try {
            if (event.getType() == NotificationType.PET_POST_DELETED || event.getType() == NotificationType.FRIEND_REQUEST_WITHDRAWN) {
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

                webSocketService.sendNotificationToUser(event.getRecipientId(), dtoConversionService.toDTO(savedNotification));

                log.info("Received new notification: {}", savedNotification);
                log.info("Notification processed successfully with ID: {}", savedNotification.getNotificationId());
            }
        } catch (Exception ex) {
            log.error("Error processing notification event: {}", event, ex);
        }
    }
}
