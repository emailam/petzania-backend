package com.example.fauna.notification.model.dto;

import com.example.fauna.notification.model.enums.NotificationType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;


@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationEventDTO {
    private UUID initiatorId;
    private UUID recipientId;
    private UUID entityId;
    private NotificationType type;
    private String message;
}
