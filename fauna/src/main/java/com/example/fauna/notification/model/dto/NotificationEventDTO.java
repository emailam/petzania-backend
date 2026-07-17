package com.example.fauna.notification;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;


@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationEvent {
    private UUID initiatorId;
    private UUID recipientId;
    private UUID entityId;
    private NotificationType type;
    private String message;
}
