package com.hyperdata.proms.module.chat.message.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Result of toggling an emoji reaction on a message")
public record ReactMessageResponse(
    @Schema(description = "Message ID", example = "019503d5-8c1a-7b2e-9f4a-1234567890ab")
    UUID messageId,
    @Schema(description = "Emoji character or shortcode", example = "👍")
    String emoji,
    @Schema(description = "True if the reaction is now active, false if removed", example = "true")
    boolean reacted) {
}
