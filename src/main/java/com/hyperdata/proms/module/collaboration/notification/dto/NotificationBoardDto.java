package com.hyperdata.proms.module.collaboration.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Notification board summary")
public record NotificationBoardDto(
    @Schema(description = "Board ID")
    UUID id,
    @Schema(description = "Board key", example = "PRJ")
    String key,
    @Schema(description = "Board name", example = "Project Alpha")
    String name) {
}
