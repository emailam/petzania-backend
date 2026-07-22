package com.example.fauna.notification.service.impl;

import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.model.dto.NotificationDTO;
import com.example.fauna.notification.model.dto.NotificationSyncDTO;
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
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class NotificationService implements INotificationService {
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final INotificationConversionService notificationConversionService;
    private final NotificationUnreadCounterService unreadCounter;


    public void isUserExists(UUID userId) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFound("User does not Exist");
        }
        // user exists baby don't worry
    }

    @Override
    public Page<NotificationDTO> getNotificationsByRecipient(UUID recipientId, int page, int size, String sortBy, String direction) {
        isUserExists(recipientId);
        Sort sort = direction.equalsIgnoreCase("desc") ? Sort.by(sortBy).descending() : Sort.by(sortBy).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);
        return notificationRepository.findByRecipientId(recipientId, pageable).map(notificationConversionService::toNotificationDTO);
    }

    @Override
    public int getUnreadNotificationCount(UUID recipientId) {
        isUserExists(recipientId);
        return unreadCounter.getCount(recipientId);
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
    @Transactional(readOnly = true)
    public NotificationSyncDTO getNotificationSync(UUID recipientId, Instant since, int limit, boolean hasNew, Instant now) {
        Instant cursor = since != null ? since : Instant.EPOCH;
        List<NotificationDTO> items = notificationRepository
                .findByRecipientIdAndCreatedAtGreaterThanOrderByCreatedAtDesc(
                        recipientId, cursor, PageRequest.of(0, limit))
                .stream()
                .map(notificationConversionService::toNotificationDTO)
                .toList();
        return NotificationSyncDTO.builder()
                .hasNew(hasNew)
                .items(items)
                .nextSince(now)
                .build();
    }

    @Override
    @Transactional
    public boolean markAsRead(UUID ownerId, UUID notificationId) {
        isUserExists(ownerId);
        Notification notification = notificationRepository.findById(notificationId).orElseThrow(() -> new NotificationNotFound("Notification does not exist"));
        if (notification.getRecipientId().equals(ownerId)) {
            int updatedRows = notificationRepository.markAsRead(notificationId);
            if (updatedRows > 0) {
                unreadCounter.decrement(ownerId);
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
        isUserExists(ownerId);
        int updatedRows = notificationRepository.markAllAsRead(ownerId);
        if (updatedRows > 0) {
            unreadCounter.reset(ownerId);
            return true;
        } else {
            return false;
        }
    }

    @Override
    public boolean deleteNotification(UUID ownerId, UUID notificationId) {
        isUserExists(ownerId);
        Notification notification = notificationRepository.findById(notificationId).orElseThrow(() -> new NotificationNotFound("Notification does not exist"));
        if (notification.getRecipientId().equals(ownerId)) {
            boolean wasUnread = notification.getStatus() == NotificationStatus.UNREAD;
            notificationRepository.deleteByNotificationId(notificationId);
            if (wasUnread) {
                unreadCounter.decrement(ownerId);
            }
            return true;
        } else {
            return false;
        }
    }
}
