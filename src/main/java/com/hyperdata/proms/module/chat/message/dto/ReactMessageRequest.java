package com.hyperdata.proms.module.chat.message.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request payload to toggle an emoji reaction on a message")
public record ReactMessageRequest(
    @Schema(description = "Emoji character or shortcode", example = "👍")
    String emoji) {

    public static final Validator<ReactMessageRequest> VALIDATOR = ValidatorBuilder.<ReactMessageRequest>of()
        .constraint(ReactMessageRequest::emoji, "emoji", c -> c.notBlank().lessThanOrEqual(32))
        .build();
}
