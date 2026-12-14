package com.hyperdata.proms.module.collaboration.notification.constant;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * Default values and validation patterns for notification settings.
 */
public final class NotificationSettingDefaults {

    public static final boolean DEFAULT_SOUND = true;
    public static final boolean DEFAULT_DESKTOP = true;
    public static final boolean DEFAULT_QUIET_ENABLED = false;
    public static final String DEFAULT_QUIET_FROM = "22:00";
    public static final String DEFAULT_QUIET_TO = "07:00";
    public static final boolean DEFAULT_MUTE_WEEKENDS = false;
    public static final Map<String, Boolean> DEFAULT_TYPES = Map.of(
        NotificationType.MENTION, true,
        NotificationType.ASSIGNED, true,
        NotificationType.APPROVAL, true,
        NotificationType.DUE, true);
    public static final Pattern TIME_PATTERN = Pattern.compile("^([01]\\d|2[0-3]):[0-5]\\d$");

    private NotificationSettingDefaults() {
    }
}
