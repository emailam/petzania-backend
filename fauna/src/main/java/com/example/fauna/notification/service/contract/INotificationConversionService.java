package com.example.fauna.notification.service.contract;

import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.model.dto.NotificationDTO;

public interface INotificationConversionService {
    NotificationDTO toNotificationDTO(Notification notification);
}
