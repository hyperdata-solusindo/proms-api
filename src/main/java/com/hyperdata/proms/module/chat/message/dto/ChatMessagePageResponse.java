package com.hyperdata.proms.module.chat.message.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

@Schema(description = "Cursor-paginated chat messages response")
public record ChatMessagePageResponse(
    @Schema(description = "List of chat messages")
    List<ChatMessageResponse> items,
    @Schema(description = "Cursor ID for fetching older messages")
    UUID nextBefore,
    @Schema(description = "Whether more older messages exist", example = "true")
    boolean hasMore) {
}
