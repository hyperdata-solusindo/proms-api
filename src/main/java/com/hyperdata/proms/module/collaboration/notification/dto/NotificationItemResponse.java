package com.hyperdata.proms.module.collaboration.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Inbox notification item")
public record NotificationItemResponse(
    @Schema(description = "Notification ID")
    UUID id,
    @Schema(description = "Notification type", example = "mention")
    String type,
    NotificationActorDto actor,
    NotificationBoardDto board,
    NotificationTaskDto task,
    @Schema(description = "Notification text")
    String text,
    @Schema(description = "Optional payload snippet")
    String snippet,
    @Schema(description = "Grouped count", example = "1")
    int groupCount,
    @Schema(description = "Whether notification has been read")
    boolean read,
    @Schema(description = "Snooze expiration timestamp")
    Instant snoozedUntil,
    NotificationApprovalDto approval,
    @Schema(description = "Creation timestamp")
    Instant createdAt) {
}
