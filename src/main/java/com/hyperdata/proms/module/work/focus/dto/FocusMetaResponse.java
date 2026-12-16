package com.hyperdata.proms.module.work.focus.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Metadata for focus session history")
public record FocusMetaResponse(
    @Schema(description = "Weekly summary")
    FocusSummaryResponse summary) {
}
