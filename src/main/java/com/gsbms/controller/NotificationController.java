package com.gsbms.controller;

import com.gsbms.dto.common.PageResponse;
import com.gsbms.dto.notification.NotificationResponse;
import com.gsbms.dto.notification.UnreadCountResponse;
import com.gsbms.service.NotificationQueryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpStatus;

/**
 * In-app notification endpoints. All reads and mutations are scoped to the
 * signed-in user; the service enforces ownership on every operation.
 */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationQueryService notificationQueryService;

    public NotificationController(NotificationQueryService notificationQueryService) {
        this.notificationQueryService = notificationQueryService;
    }

    /** Paged notification list for the current user. */
    @GetMapping
    public PageResponse<NotificationResponse> list(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return notificationQueryService.list(unreadOnly, page, size);
    }

    /** Unread badge count + poll interval hint. */
    @GetMapping("/unread-count")
    public UnreadCountResponse unreadCount() {
        return notificationQueryService.unreadCount();
    }

    /** Mark a single notification as read. */
    @PatchMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@PathVariable Long id) {
        notificationQueryService.markRead(id);
    }

    /** Mark all of the current user's notifications as read. */
    @PatchMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead() {
        notificationQueryService.markAllRead();
    }
}
