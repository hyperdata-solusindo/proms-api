package com.hyperdata.proms.module.collaboration.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Bulk mark-all-read result")
public record ReadAllNotificationsResponse(
    @Schema(description = "Number of notifications marked as read", example = "12")
    int updatedCount) {
}
