package com.example.fauna.notification.model.dto;

import com.example.fauna.notification.model.enums.NotificationType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;


@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationEventDTO {
    private UUID initiatorId;
    private UUID recipientId;
    private NotificationType type;
    private String message;
    @Builder.Default
    private Map<String, Object> payload = new HashMap<>();
}
