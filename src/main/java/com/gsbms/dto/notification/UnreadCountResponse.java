package com.gsbms.dto.notification;

/**
 * Unread badge payload. {@code pollSeconds} comes from the configurable
 * {@code notifications.poll.interval.seconds} setting so the browser never
 * hard-codes the refresh interval.
 */
public record UnreadCountResponse(long count, int pollSeconds) {
}
