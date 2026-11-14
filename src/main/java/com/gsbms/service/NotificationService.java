package com.gsbms.service;

import com.gsbms.domain.enums.NotificationType;
import com.gsbms.entity.Notification;
import com.gsbms.entity.UserAccount;
import com.gsbms.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates in-app notifications for a single recipient. Notification delivery is
 * best-effort inside the caller's transaction: the business operation is the
 * primary record, so an absent recipient simply produces no notification.
 */
@Service
public class NotificationService {

    private static final int TITLE_MAX = 150;
    private static final int MESSAGE_MAX = 500;

    private final NotificationRepository notificationRepository;

    public NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Transactional
    public void notify(UserAccount recipient, NotificationType type, String title, String message,
                       String relatedEntityType, Long relatedEntityId) {
        if (recipient == null) {
            return;
        }
        notificationRepository.save(new Notification(recipient, type,
                truncate(title, TITLE_MAX), truncate(message, MESSAGE_MAX),
                relatedEntityType, relatedEntityId));
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}