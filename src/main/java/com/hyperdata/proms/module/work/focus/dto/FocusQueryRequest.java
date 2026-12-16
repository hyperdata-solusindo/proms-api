package com.hyperdata.proms.module.work.focus.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import com.hyperdata.proms.common.util.Messages;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

@Schema(description = "Focus session history query")
public record FocusQueryRequest(
    @Schema(description = "Range start date (inclusive)", example = "2026-10-26")
    LocalDate from,
    @Schema(description = "Range end date (exclusive)", example = "2026-11-01")
    LocalDate to) {

    public static final Validator<FocusQueryRequest> VALIDATOR = ValidatorBuilder.<FocusQueryRequest>of()
        .constraint(FocusQueryRequest::from, "from", c -> c.notNull())
        .constraint(FocusQueryRequest::to, "to", c -> c.notNull())
        .constraintOnTarget(
            req -> req.from() == null || req.to() == null || !req.to().isBefore(req.from()),
            "to",
            "date.invalid",
            Messages.get("focus.error.date_range"))
        .build();
}
