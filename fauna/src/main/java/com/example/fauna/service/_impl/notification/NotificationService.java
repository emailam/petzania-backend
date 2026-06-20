package com.example.fauna.service._impl.notification;

import com.example.fauna.exception.notification.NotificationNotFound;
import com.example.fauna.exception.user.UserNotFound;
import com.example.fauna.model.dto.notification.NotificationDTO;
import com.example.fauna.model.entity.notification.Notification;
import com.example.fauna.model.enumeration.NotificationStatus;
import com.example.fauna.repository.notification.NotificationRepository;
import com.example.fauna.repository.user_management.UserRepository;
import com.example.fauna.service.IDTOConversionService;
import com.example.fauna.service._impl.notification.NotificationUnreadCounterService;
import com.example.fauna.service.notification.INotificationService;
import com.example.fauna.service.IWebSocketService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
@Slf4j
public class NotificationService implements INotificationService {
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final IDTOConversionService dtoConversionService;
    private final IWebSocketService webSocketService;
    private final NotificationUnreadCounterService unreadCounter;


    public void isUserExists(UUID userId) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFound("User does not Exist");
        }
        // user exists baby don't worry
    }

    @Override
    public Page<NotificationDTO> getNotificationsByRecipient(UUID recipientId, int page, int size, String sortBy, String direction) {
        log.info("Getting notifications for recipient: {}", recipientId);
        isUserExists(recipientId);
        Sort sort = direction.equalsIgnoreCase("desc") ? Sort.by(sortBy).descending() : Sort.by(sortBy).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);
        return notificationRepository.findByRecipientId(recipientId, pageable).map(dtoConversionService::toDTO);
    }

    @Override
    public int getUnreadNotificationCount(UUID recipientId) {
        log.info("Getting unread notification count for recipient: {}", recipientId);
        isUserExists(recipientId);
        return unreadCounter.getCount(recipientId);
    }

    @Override
    @Transactional
    public boolean markAsRead(UUID ownerId, UUID notificationId) {
        log.info("Marking notification as read: {}", notificationId);
        isUserExists(ownerId);
        Notification notification = notificationRepository.findById(notificationId).orElseThrow(() -> new NotificationNotFound("Notification does not exist"));
        if (notification.getRecipientId().equals(ownerId)) {
            int updatedRows = notificationRepository.markAsRead(notificationId);
            if (updatedRows > 0) {
                unreadCounter.decrement(ownerId);
                int newCount = unreadCounter.getCount(ownerId);
                webSocketService.sendNotificationCountUpdate(ownerId, newCount);
                return true;
            } else {
                return false;
            }
        } else {
            return false;
        }
    }

    @Override
    public boolean markAllRead(UUID ownerId) {
        log.info("Marking all notifications as read for userId: {}", ownerId);
        isUserExists(ownerId);
        int updatedRows = notificationRepository.markAllAsRead(ownerId);
        if (updatedRows > 0) {
            unreadCounter.reset(ownerId);
            int newCount = unreadCounter.getCount(ownerId);
            webSocketService.sendNotificationCountUpdate(ownerId, newCount);
            return true;
        } else {
            return false;
        }
    }

    @Override
    public boolean deleteNotification(UUID ownerId, UUID notificationId) {
        log.info("Deleting notification: {}", notificationId);
        isUserExists(ownerId);
        Notification notification = notificationRepository.findById(notificationId).orElseThrow(() -> new NotificationNotFound("Notification does not exist"));
        if (notification.getRecipientId().equals(ownerId)) {
            boolean wasUnread = notification.getStatus() == NotificationStatus.UNREAD;
            notificationRepository.deleteByNotificationId(notificationId);
            if (wasUnread) {
                unreadCounter.decrement(ownerId);
            }
            int newCount = unreadCounter.getCount(ownerId);
            webSocketService.sendNotificationCountUpdate(ownerId, newCount);
            return true;
        } else {
            return false;
        }
    }
}
