package com.hyperdata.proms.module.collaboration.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Notification task reference")
public record NotificationTaskDto(
    @Schema(description = "Task ID")
    UUID id,
    @Schema(description = "Task key", example = "PRJ-42")
    String key,
    @Schema(description = "Task title", example = "Implement inbox")
    String title) {
}
