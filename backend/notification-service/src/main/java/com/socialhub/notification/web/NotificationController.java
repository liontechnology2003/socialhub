package com.socialhub.notification.web;

import com.socialhub.notification.domain.Notification;
import com.socialhub.notification.service.NotificationService;
import com.socialhub.notification.web.dto.MarkReadRequest;
import com.socialhub.notification.web.dto.NotificationResponse;
import com.socialhub.notification.web.dto.UnreadCount;
import com.socialhub.platform.common.security.CurrentUser;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    public org.springframework.data.domain.Page<NotificationResponse> list(
            @PageableDefault(size = 20, sort = "createdAt", direction = org.springframework.data.domain.Sort.Direction.DESC) Pageable pageable) {
        UUID userId = CurrentUser.requireId();
        return service.listForUser(userId, pageable).map(NotificationResponse::from);
    }

    @GetMapping("/unread-count")
    public UnreadCount unreadCount() {
        UUID userId = CurrentUser.requireId();
        return new UnreadCount(service.countUnreadForUser(userId));
    }

    @GetMapping("/{notificationId}")
    public NotificationResponse get(@PathVariable UUID notificationId) {
        UUID userId = CurrentUser.requireId();
        Notification notification =
                service
                        .getByIdAndUser(notificationId, userId)
                        .orElseThrow(() -> new NotificationNotFoundException(notificationId));
        return NotificationResponse.from(notification);
    }

    @PatchMapping("/{notificationId}/read")
    public NotificationResponse markRead(@PathVariable UUID notificationId, @RequestBody MarkReadRequest request) {
        UUID userId = CurrentUser.requireId();
        Notification notification = service.markRead(notificationId, userId);
        return NotificationResponse.from(notification);
    }

    @PatchMapping("/read-all")
    public int markAllRead() {
        UUID userId = CurrentUser.requireId();
        return service.markAllRead(userId);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    private static class NotificationNotFoundException extends RuntimeException {
        NotificationNotFoundException(UUID id) {
            super("Notification not found: " + id);
        }
    }
}
