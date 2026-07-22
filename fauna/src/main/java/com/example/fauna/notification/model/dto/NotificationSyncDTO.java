package com.example.fauna.notification.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationSyncDTO {
    private boolean hasNew;
    private List<NotificationDTO> items;
    private Instant nextSince;
}
