package com.gsbms.dto.notification;

import com.gsbms.domain.enums.NotificationType;
import java.time.Instant;

/** One in-app notification belonging to the signed-in user. */
public record NotificationResponse(
        Long id,
        NotificationType type,
        String title,
        String message,
        String relatedEntityType,
        Long relatedEntityId,
        boolean read,
        Instant readAt,
        Instant createdAt
) {
}
