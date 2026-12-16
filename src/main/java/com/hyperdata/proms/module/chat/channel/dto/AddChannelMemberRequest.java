package com.hyperdata.proms.module.chat.channel.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Request payload to add a member to a chat channel")
public record AddChannelMemberRequest(
    @Schema(
        description = "User ID to add",
        example = "0193a1b2-7c4d-7e8f-9a0b-1c2d3e4f5a60")
    UUID userId) {

    public static final Validator<AddChannelMemberRequest> VALIDATOR = ValidatorBuilder.<AddChannelMemberRequest>of()
        .constraintOnTarget(
            req -> req.userId() != null,
            "userId",
            "userId.notNull",
            "userId is required")
        .build();
}
