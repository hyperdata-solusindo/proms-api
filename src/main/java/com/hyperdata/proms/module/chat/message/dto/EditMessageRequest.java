package com.hyperdata.proms.module.chat.message.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request payload to edit an existing chat message")
public record EditMessageRequest(
    @Schema(
        description = "Updated message text content",
        example = "Halo tim, sprint review diundur ke jam 15:00 ya.")
    String text) {

    public static final Validator<EditMessageRequest> VALIDATOR = ValidatorBuilder.<EditMessageRequest>of()
        .constraint(EditMessageRequest::text, "text", c -> c.notBlank().lessThanOrEqual(10000))
        .build();
}
