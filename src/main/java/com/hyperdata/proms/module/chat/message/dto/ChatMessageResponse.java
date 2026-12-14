package com.hyperdata.proms.module.chat.message.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.util.UUID;

@Schema(description = "Chat message response")
public record ChatMessageResponse(
    @Schema(description = "Message ID", example = "019503d5-8c1a-7b2e-9f4a-222222222222")
    UUID id,
    @Schema(description = "Channel ID", example = "019503d5-8c1a-7b2e-9f4a-333333333333")
    UUID channelId,
    @Schema(description = "Sender user ID", example = "019503d5-8c1a-7b2e-9f4a-111111111111")
    UUID userId,
    @Schema(description = "Sender details")
    MessageSenderResponse sender,
    @Schema(description = "Parent message ID if reply")
    UUID parentId,
    @Schema(description = "Message text", example = "Halo tim, sprint review jam 14:00 ya.")
    String text,
    @Schema(description = "JSON array of attached files", example = "[]")
    String files,
    @Schema(description = "Whether the message is pinned", example = "false")
    boolean isPinned,
    @Schema(description = "Timestamp when pinned")
    OffsetDateTime pinnedAt,
    @Schema(description = "User ID who pinned the message")
    UUID pinnedBy,
    @Schema(description = "Linked task ID")
    UUID taskId,
    @Schema(description = "Timestamp when edited")
    OffsetDateTime editedAt,
    @Schema(description = "Timestamp when created")
    OffsetDateTime createdAt,
    @Schema(description = "Timestamp when updated")
    OffsetDateTime updatedAt) {
}
