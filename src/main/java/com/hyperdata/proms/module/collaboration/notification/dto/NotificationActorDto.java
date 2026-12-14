package com.hyperdata.proms.module.collaboration.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Notification actor summary (never exposes email)")
public record NotificationActorDto(
    @Schema(description = "Actor user ID")
    UUID id,
    @Schema(description = "Actor full name", example = "Budi Santoso")
    String fullName) {
}
