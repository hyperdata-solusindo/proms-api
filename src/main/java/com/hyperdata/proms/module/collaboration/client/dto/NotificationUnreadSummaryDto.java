package com.hyperdata.proms.module.collaboration.client.dto;

import java.util.Map;

public record NotificationUnreadSummaryDto(
    long unreadCount,
    long snoozedCount,
    Map<String, Long> typeCounts) {
}
