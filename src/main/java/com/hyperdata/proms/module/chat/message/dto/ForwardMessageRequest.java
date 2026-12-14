package com.hyperdata.proms.module.chat.message.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

@Schema(description = "Request payload to forward a message to one or more channels")
public record ForwardMessageRequest(
    @Schema(
        description = "Target channel IDs to forward the message into",
        example = "[\"019503d5-8c1a-7b2e-9f4a-1234567890ab\"]")
    List<UUID> targetChannelIds) {

    public static final Validator<ForwardMessageRequest> VALIDATOR = ValidatorBuilder.<ForwardMessageRequest>of()
        .constraint(ForwardMessageRequest::targetChannelIds, "targetChannelIds",
            c -> c.notNull().notEmpty().lessThanOrEqual(20))
        .build();
}
