package com.hyperdata.proms.module.workspace.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Workspace invitation details")
public record WorkspaceInvitationResponse(
    @Schema(description = "Invitation ID", example = "0195a1b2-3c4d-7e8f-9a0b-1c2d3e4f5a6b")
    UUID id,
    @Schema(description = "Invitee email", example = "siti@example.com")
    String email,
    @Schema(description = "Assigned role", example = "MEMBER")
    String role,
    @Schema(description = "Invitation status", example = "PENDING")
    String status,
    @Schema(description = "Expiration timestamp", example = "2026-12-21T15:00:00Z")
    Instant expiresAt,
    @Schema(description = "Creation timestamp", example = "2026-12-14T15:00:00Z")
    Instant createdAt) {
}
