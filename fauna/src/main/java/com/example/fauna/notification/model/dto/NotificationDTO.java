package com.example.fauna.notification.model.dto;

import com.example.fauna.notification.model.enums.NotificationStatus;
import com.example.fauna.notification.model.enums.NotificationType;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationDTO {
    private UUID notificationId;
    private UUID initiatorId;
    private UUID recipientId;
    private NotificationType type;
    @Size(max = 255, message = "Message must not exceed 255 characters.")
    private String message;
    private NotificationStatus status;
    private Instant createdAt;
    private String imageUrl;
    @Builder.Default
    private Map<String, Object> payload = new HashMap<>();
}
