package com.hyperdata.proms.module.work.search.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import com.hyperdata.proms.module.work.search.constant.SearchType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.regex.Pattern;

@Schema(description = "Global search query")
public record SearchQueryRequest(
    @Schema(description = "Search term", example = "NB-12")
    String q,
    @Schema(description = "Comma-separated types: task,board,person", example = "task,board,person")
    String types,
    @Schema(description = "Maximum results", example = "20")
    Integer limit) {

    private static final Pattern TYPES_PATTERN = Pattern.compile(
        "^(" + SearchType.TASK + "|" + SearchType.BOARD + "|" + SearchType.PERSON + ")"
            + "(,(" + SearchType.TASK + "|" + SearchType.BOARD + "|" + SearchType.PERSON + "))*$");

    public static final Validator<SearchQueryRequest> VALIDATOR = ValidatorBuilder.<SearchQueryRequest>of()
        .constraint(SearchQueryRequest::q, "q", c -> c.notBlank().lessThanOrEqual(100))
        .constraintOnTarget(
            req -> req.types() == null || TYPES_PATTERN.matcher(req.types()).matches(),
            "types",
            "types.invalid",
            "types must be a comma-separated subset of task,board,person")
        .constraintOnTarget(
            req -> req.limit() == null || (req.limit() >= 1 && req.limit() <= 100),
            "limit",
            "limit.invalid",
            "limit must be between 1 and 100")
        .build();
}
