package com.hyperdata.proms.module.collaboration.notification.constant;

import java.util.Set;

/**
 * Allowed approval decisions on inbox approval notifications.
 */
public final class NotificationDecision {

    public static final String APPROVED = "approved";
    public static final String REJECTED = "rejected";

    public static final Set<String> ALLOWED_DECISIONS = Set.of(APPROVED, REJECTED);

    private NotificationDecision() {
    }
}
