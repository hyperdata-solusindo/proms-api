package com.hyperdata.proms.module.chat.channel.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Request payload to start or retrieve a direct message chat")
public record CreateDirectChatRequest(
    @Schema(description = "Target user ID for direct message", example = "0195a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5f")
    UUID targetUserId) {

    public static final Validator<CreateDirectChatRequest> VALIDATOR = ValidatorBuilder.<CreateDirectChatRequest>of()
        .constraintOnObject(CreateDirectChatRequest::targetUserId, "targetUserId", c -> c.notNull())
        .build();
}
