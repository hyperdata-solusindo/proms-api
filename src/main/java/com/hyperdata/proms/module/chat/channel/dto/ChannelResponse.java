package com.hyperdata.proms.module.chat.channel.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Chat channel summary response")
public record ChannelResponse(
    @Schema(description = "Channel ID", example = "0195a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5b")
    UUID id,
    @Schema(description = "Channel name", example = "general")
    String name,
    @Schema(description = "Channel slug", example = "general")
    String slug,
    @Schema(description = "Channel description", example = "General workspace discussion")
    String description,
    @Schema(description = "Channel topic", example = "Welcome to PROMS!")
    String topic,
    @Schema(description = "Channel scope (workspace, board)", example = "workspace")
    String scope,
    @Schema(description = "Channel type (public, private, direct_message)", example = "public")
    String type,
    @Schema(description = "Board ID if board-scoped", example = "0195a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5c")
    UUID boardId,
    @Schema(description = "Workstream ID if associated", example = "0195a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5d")
    UUID workstreamId,
    @Schema(description = "Whether this is a default channel", example = "false")
    boolean isDefault,
    @Schema(description = "Whether this channel is archived", example = "false")
    boolean isArchived,
    @Schema(description = "Creator user ID", example = "0195a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5e")
    UUID createdBy,
    @Schema(description = "Creation timestamp")
    Instant createdAt,
    @Schema(description = "Last update timestamp")
    Instant updatedAt) {
}
