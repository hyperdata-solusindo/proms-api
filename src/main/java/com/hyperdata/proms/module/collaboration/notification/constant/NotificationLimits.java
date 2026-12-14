package com.hyperdata.proms.module.collaboration.notification.constant;

/**
 * Pagination, idempotency, and rate-limit constants for Inbox & Notifications.
 */
public final class NotificationLimits {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;
    public static final int MIN_LIMIT = 1;
    public static final int IDEMPOTENCY_KEY_MIN = 8;
    public static final int IDEMPOTENCY_KEY_MAX = 128;
    public static final long TEST_RATE_LIMIT_CAPACITY = 1L;
    public static final long TEST_RATE_LIMIT_REFILL_MINUTES = 1L;
    public static final String TEST_RATE_LIMIT_PREFIX = "notif-test:";
    public static final String DECISION_IDEMPOTENCY_PREFIX = "notif-decision:";

    private NotificationLimits() {
    }
}
