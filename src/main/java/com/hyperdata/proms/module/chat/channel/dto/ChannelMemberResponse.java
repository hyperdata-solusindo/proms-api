package com.hyperdata.proms.module.chat.channel.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Chat channel member response enriched with workspace user profile")
public record ChannelMemberResponse(
    @Schema(description = "Membership ID", example = "0195a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a60")
    UUID id,
    @Schema(description = "Channel ID", example = "0195a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5b")
    UUID channelId,
    @Schema(description = "User ID", example = "0195a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5e")
    UUID userId,
    @Schema(description = "Member display name", example = "Alex Rivera")
    String name,
    @Schema(description = "Member email", example = "alex.rivera@example.com")
    String email,
    @Schema(description = "Member avatar URL", example = "https://cdn.example.com/avatars/alex.png")
    String avatarUrl,
    @Schema(description = "Member role (creator, admin, member)", example = "member")
    String role,
    @Schema(description = "Whether channel is starred by member", example = "false")
    boolean isStarred,
    @Schema(description = "Whether channel is muted by member", example = "false")
    boolean isMuted,
    @Schema(description = "Timestamp when member joined")
    Instant joinedAt) {
}
