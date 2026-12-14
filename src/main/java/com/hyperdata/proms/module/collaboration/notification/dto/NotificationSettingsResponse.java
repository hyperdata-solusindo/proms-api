package com.hyperdata.proms.module.collaboration.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Map;

@Schema(description = "User notification preferences")
public record NotificationSettingsResponse(
    @Schema(description = "Play sound on new notifications", example = "true")
    boolean sound,
    @Schema(description = "Show desktop push notifications", example = "true")
    boolean desktop,
    @Schema(description = "Per-type notification toggles")
    Map<String, Boolean> types,
    QuietHoursDto quietHours,
    @Schema(description = "Mute notifications on weekends", example = "false")
    boolean muteWeekends,
    @Schema(description = "Optimistic concurrency version")
    Instant version) {
}
