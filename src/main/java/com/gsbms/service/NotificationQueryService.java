package com.gsbms.service;

import com.gsbms.dto.common.PageResponse;
import com.gsbms.dto.notification.NotificationResponse;
import com.gsbms.dto.notification.UnreadCountResponse;
import com.gsbms.entity.Notification;
import com.gsbms.exception.ApiException;
import com.gsbms.repository.NotificationRepository;
import com.gsbms.security.AppUserDetails;
import com.gsbms.security.CurrentUser;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads and updates the signed-in user's in-app notifications.
 * Every operation is scoped to the caller's user account id; the service
 * never allows one user to access another user's notifications.
 */
@Service
public class NotificationQueryService {

    private static final int MAX_PAGE_SIZE = 50;

    @Value("${notifications.poll.interval.seconds:30}")
    private int pollIntervalSeconds;

    private final NotificationRepository notificationRepository;

    public NotificationQueryService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    /** Paged notification list. When {@code unreadOnly} is true, only unread rows are returned. */
    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> list(boolean unreadOnly, int page, int size) {
        AppUserDetails current = CurrentUser.require();
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        int safePage = Math.max(page, 0);
        PageRequest pageable = PageRequest.of(safePage, safeSize);

        Page<Notification> resultPage;
        if (unreadOnly) {
            resultPage = notificationRepository
                    .findByUserAccountIdAndReadFalseOrderByCreatedAtDesc(current.getId(), pageable);
        } else {
            resultPage = notificationRepository
                    .findByUserAccountIdOrderByCreatedAtDesc(current.getId(), pageable);
        }
        return PageResponse.from(resultPage, this::toResponse);
    }

    /** Current unread badge count plus the client poll interval in seconds. */
    @Transactional(readOnly = true)
    public UnreadCountResponse unreadCount() {
        AppUserDetails current = CurrentUser.require();
        long count = notificationRepository.countByUserAccountIdAndReadFalse(current.getId());
        return new UnreadCountResponse(count, pollIntervalSeconds);
    }

    /** Mark one notification as read. Ownership is verified before the update. */
    @Transactional
    public void markRead(Long notificationId) {
        AppUserDetails current = CurrentUser.require();
        Notification notification = notificationRepository
                .findByIdAndUserAccountId(notificationId, current.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOTIFICATION_NOT_FOUND",
                        "No notification with id " + notificationId + " belongs to your account."));
        notification.markRead();
        notificationRepository.save(notification);
    }

    /** Mark every unread notification for the current user as read in a single bulk update. */
    @Transactional
    public void markAllRead() {
        AppUserDetails current = CurrentUser.require();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        notificationRepository.markAllRead(current.getId(), now);
    }

    /* ------------------------------------------------------------------ */
    /* Mapping                                                             */
    /* ------------------------------------------------------------------ */

    private NotificationResponse toResponse(Notification n) {
        return new NotificationResponse(
                n.getId(),
                n.getType(),
                n.getTitle(),
                n.getMessage(),
                n.getRelatedEntityType(),
                n.getRelatedEntityId(),
                n.isRead(),
                n.getReadAt(),
                n.getCreatedAt());
    }
}
