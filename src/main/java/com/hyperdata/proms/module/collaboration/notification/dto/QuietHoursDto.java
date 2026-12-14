package com.hyperdata.proms.module.collaboration.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Quiet hours configuration")
public record QuietHoursDto(
    @Schema(description = "Whether quiet hours are enabled", example = "false")
    Boolean enabled,
    @Schema(description = "Start time in HH:mm", example = "22:00")
    String from,
    @Schema(description = "End time in HH:mm", example = "07:00")
    String to) {
}
