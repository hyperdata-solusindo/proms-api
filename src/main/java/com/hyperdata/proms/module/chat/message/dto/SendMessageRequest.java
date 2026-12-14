package com.hyperdata.proms.module.chat.message.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Request payload to send a chat message")
public record SendMessageRequest(
    @Schema(description = "Message text content", example = "Halo tim, sprint review jam 14:00 ya.")
    String text,
    @Schema(
        description = "Optional parent message ID when replying",
        example = "019503d5-8c1a-7b2e-9f4a-1234567890ab")
    UUID parentId,
    @Schema(description = "Optional JSON array string of attached files", example = "[]")
    String files,
    @Schema(
        description = "Optional linked task ID",
        example = "019503d5-8c1a-7b2e-9f4a-abcdef123456")
    UUID taskId) {

    public static final Validator<SendMessageRequest> VALIDATOR = ValidatorBuilder.<SendMessageRequest>of()
        .constraint(SendMessageRequest::text, "text", c -> c.notBlank().lessThanOrEqual(10000))
        .build();
}
