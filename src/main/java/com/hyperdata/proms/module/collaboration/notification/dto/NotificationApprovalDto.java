package com.hyperdata.proms.module.collaboration.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Approval metadata for approval notifications")
public record NotificationApprovalDto(
    @Schema(description = "Approval entity type", example = "expense")
    String entityType,
    @Schema(description = "Approval entity ID")
    UUID entityId,
    @Schema(description = "Whether current user can decide", example = "true")
    boolean canDecide,
    @Schema(description = "Recorded decision", example = "approved")
    String decision,
    @Schema(description = "Decision reason", example = "Approved within budget")
    String decisionReason) {
}
