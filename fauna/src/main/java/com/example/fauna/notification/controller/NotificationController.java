package com.example.fauna.notification.controller;

import com.example.fauna._common.annotation.RateLimit;
import com.example.fauna.notification.service.contract.INotificationService;
import com.example.fauna.notification.model.dto.NotificationDTO;
import com.example.fauna.notification.model.dto.NotificationSyncDTO;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna._common.util.SecurityUtils;
import com.example.fauna._common.util.SyncETag;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/notifications")
@Tag(name = "Notifications", description = "Notification management endpoints")
public class NotificationController {
    @SuppressFBWarnings(value = "EI_EXPOSE_REP2", justification = "Injected Spring Bean, safe for use here")
    private final INotificationService notificationService;

    @Operation(summary = "Get notifications for a user with pagination")
    @GetMapping("")
    @RateLimit
    public ResponseEntity<Page<NotificationDTO>> getUserNotifications(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();
        Page<NotificationDTO> notifications = notificationService.getNotificationsByRecipient(userId, page, size, sortBy, direction);
        return notifications.isEmpty() ? ResponseEntity.noContent().build() : ResponseEntity.ok(notifications);
    }

    @Operation(summary = "Poll for new notifications since a cursor (hasNew flag + deltas)")
    @GetMapping("/sync")
    @RateLimit(requests = 120, duration = 60)
    public ResponseEntity<NotificationSyncDTO> sync(
            @RequestParam(required = false) Instant since,
            @RequestParam(defaultValue = "50") int limit,
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        Instant now = Instant.now();
        int cappedLimit = Math.min(Math.max(limit, 1), 100);

        boolean hasNew = notificationService.hasUnreadNotifications(userId);
        Instant maxCreated = notificationService.latestNotificationTimestamp(userId);
        String etag = SyncETag.of(userId, hasNew, maxCreated);
        if (etag.equals(ifNoneMatch)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).build();
        }

        NotificationSyncDTO body = notificationService.getNotificationSync(userId, since, cappedLimit, hasNew, now);
        return ResponseEntity.ok().eTag(etag).body(body);
    }

    @Operation(summary = "Get unread notification count")
    @GetMapping("/unread-count")
    @RateLimit
    public ResponseEntity<Integer> getUnreadNotificationCount() {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();
        Integer count = notificationService.getUnreadNotificationCount(userId);
        return ResponseEntity.ok(count);
    }

    @Operation(summary = "Mark notification as read")
    @PutMapping("/mark-read/{notificationId}")
    @RateLimit
    public ResponseEntity<String> markAsRead(@PathVariable UUID notificationId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();
        boolean updated = notificationService.markAsRead(userId, notificationId);
        if (updated) {
            return ResponseEntity.ok("Notification marked as read");
        } else {
            return ResponseEntity.badRequest().body("Notification not found or already read");
        }
    }

    @Operation(summary = "Mark all notifications as read")
    @PutMapping("/mark-all-read")
    @RateLimit
    public ResponseEntity<String> markAllRead(){
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();
        boolean updated = notificationService.markAllRead(userId);
        if(updated){
            return ResponseEntity.ok("All notifications marked as read");
        } else {
            return ResponseEntity.badRequest().body("There are no unread notifications");
        }
    }

    @Operation(summary = "Delete a notification")
    @DeleteMapping("/{notificationId}")
    @RateLimit
    public ResponseEntity<String> deleteNotification(@PathVariable UUID notificationId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();
        boolean deleted = notificationService.deleteNotification(userId, notificationId);
        if (deleted) {
            return ResponseEntity.ok("Notification deleted successfully");
        } else {
            return ResponseEntity.badRequest().body("Notification not found");
        }
    }

}
