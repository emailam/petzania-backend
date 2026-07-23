package com.example.fauna.notification.service.impl;

import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.model.dto.NotificationDTO;
import com.example.fauna.notification.model.exception.NotificationNotFound;
import com.example.fauna.notification.model.enums.NotificationStatus;
import com.example.fauna.notification.repository.NotificationRepository;
import com.example.fauna.notification.service.contract.INotificationConversionService;
import com.example.fauna.notification.service.contract.INotificationService;
import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class NotificationService implements INotificationService {
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final INotificationConversionService notificationConversionService;


    public void isUserExists(UUID userId) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFound("User does not Exist");
        }
    }

    @Override
    public Page<NotificationDTO> getNotificationsByRecipient(UUID recipientId, int page, int size, String sortBy, String direction) {
        isUserExists(recipientId);
        Sort sort = direction.equalsIgnoreCase("desc") ? Sort.by(sortBy).descending() : Sort.by(sortBy).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);
        return notificationRepository.findByRecipientId(recipientId, pageable).map(notificationConversionService::toNotificationDTO);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasUnreadNotifications(UUID recipientId) {
        return notificationRepository.existsByRecipientIdAndStatus(recipientId, NotificationStatus.UNREAD);
    }

    @Override
    @Transactional(readOnly = true)
    public Instant latestNotificationTimestamp(UUID recipientId) {
        return notificationRepository.findMaxCreatedAt(recipientId);
    }

    @Override
    @Transactional
    public boolean markAsRead(UUID ownerId, UUID notificationId) {
        isUserExists(ownerId);
        Notification notification = notificationRepository.findById(notificationId).orElseThrow(() -> new NotificationNotFound("Notification does not exist"));
        if (notification.getRecipientId().equals(ownerId)) {
            return notificationRepository.markAsRead(notificationId) > 0;
        } else {
            return false;
        }
    }

    @Override
    public boolean markAllRead(UUID ownerId) {
        isUserExists(ownerId);
        return notificationRepository.markAllAsRead(ownerId) > 0;
    }

    @Override
    public boolean deleteNotification(UUID ownerId, UUID notificationId) {
        isUserExists(ownerId);
        Notification notification = notificationRepository.findById(notificationId).orElseThrow(() -> new NotificationNotFound("Notification does not exist"));
        if (notification.getRecipientId().equals(ownerId)) {
            notificationRepository.deleteByNotificationId(notificationId);
            return true;
        } else {
            return false;
        }
    }
}
