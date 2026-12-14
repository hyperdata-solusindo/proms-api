package com.hyperdata.proms.module.chat.message.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Grouped reaction summary for a chat message")
public record MessageReactionGroupResponse(
    @Schema(description = "Emoji character or shortcode", example = "👍")
    String emoji,
    @Schema(description = "Total number of users who reacted with this emoji", example = "2")
    long count,
    @Schema(description = "Users who reacted with this emoji")
    List<MessageSenderResponse> users) {
}
