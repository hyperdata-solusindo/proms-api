package com.hyperdata.proms.module.collaboration.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

@Schema(description = "Inbox pagination and counter metadata")
public record InboxMetaResponse(
    @Schema(description = "Opaque cursor for next page")
    String nextCursor,
    @Schema(description = "Total unread active notifications", example = "5")
    long unreadCount,
    @Schema(description = "Total snoozed active notifications", example = "2")
    long snoozedCount,
    @Schema(description = "Unread count per notification type")
    Map<String, Long> typeCounts) {
}
