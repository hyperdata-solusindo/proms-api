package com.hyperdata.proms.module.collaboration.notification.constant;

import java.util.Set;

/**
 * Allowed notification types and filter values for Inbox & Notifications.
 */
public final class NotificationType {

    public static final String ALL = "all";
    public static final String MENTION = "mention";
    public static final String ASSIGNED = "assigned";
    public static final String STATUS = "status";
    public static final String DUE = "due";
    public static final String APPROVAL = "approval";
    public static final String FORM = "form";
    public static final String MILESTONE = "milestone";
    public static final String COMMENT = "comment";
    public static final String BOARD_MEMBER = "board_member";
    public static final String FEEDBACK = "feedback";
    public static final String STANDUP = "standup";

    public static final Set<String> ALLOWED_TYPES = Set.of(
        MENTION,
        ASSIGNED,
        STATUS,
        DUE,
        APPROVAL,
        FORM,
        MILESTONE,
        COMMENT,
        BOARD_MEMBER,
        FEEDBACK,
        STANDUP);

    public static final Set<String> FILTER_VALUES = Set.of(
        ALL,
        MENTION,
        ASSIGNED,
        STATUS,
        DUE,
        APPROVAL,
        FORM,
        MILESTONE,
        COMMENT,
        BOARD_MEMBER,
        FEEDBACK,
        STANDUP);

    private NotificationType() {
    }
}
