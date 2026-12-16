package com.hyperdata.proms.module.work.focus.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

@Schema(description = "Focus session weekly summary")
public record FocusSummaryResponse(
    @Schema(description = "Total focused seconds", example = "12600")
    long totalSec,
    @Schema(description = "Total focused minutes", example = "210")
    long totalMin,
    @Schema(description = "Weekly capacity in minutes", example = "2400")
    int capacityMin,
    @Schema(description = "Range start date", example = "2026-10-26")
    LocalDate weekStart,
    @Schema(description = "Range end date", example = "2026-11-01")
    LocalDate weekEnd) {
}
