package com.hyperdata.proms.module.work.focus.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Request payload to save a focus session")
public record CreateFocusSessionRequest(
    @Schema(description = "Session start (ISO UTC)", example = "2026-10-28T01:00:00Z")
    Instant startedAt,
    @Schema(description = "Session end (ISO UTC)", example = "2026-10-28T01:50:00Z")
    Instant endedAt,
    @Schema(description = "Optional task ID; accepted for backward compatibility and ignored")
    UUID taskId) {

    public static final Validator<CreateFocusSessionRequest> VALIDATOR = ValidatorBuilder
        .<CreateFocusSessionRequest>of()
        .constraint(CreateFocusSessionRequest::startedAt, "startedAt", c -> c.notNull())
        .constraint(CreateFocusSessionRequest::endedAt, "endedAt", c -> c.notNull())
        .build();
}
