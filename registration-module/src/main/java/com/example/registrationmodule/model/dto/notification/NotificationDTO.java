package com.example.registrationmodule.model.dto.notification;

import com.example.registrationmodule.model.enumeration.NotificationStatus;
import com.example.registrationmodule.model.enumeration.NotificationType;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationDTO {
    private UUID notificationId;
    private UUID initiatorId;
    private UUID recipientId;
    private UUID entityId;
    private NotificationType type;
    @Size(max = 255, message = "Message must not exceed 255 characters.")
    private String message;
    private NotificationStatus status;
    private Instant createdAt;
}
