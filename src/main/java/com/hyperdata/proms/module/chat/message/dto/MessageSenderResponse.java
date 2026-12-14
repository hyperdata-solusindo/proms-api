package com.hyperdata.proms.module.chat.message.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Minimal sender/actor info for a chat message")
public record MessageSenderResponse(
    @Schema(description = "User ID", example = "019503d5-8c1a-7b2e-9f4a-111111111111")
    UUID id,
    @Schema(description = "Display name", example = "Budi Santoso")
    String name,
    @Schema(description = "Avatar URL", example = "https://cdn.example.com/avatars/budi.png")
    String avatarUrl) {
}
