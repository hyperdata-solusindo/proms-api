package com.hyperdata.proms.module.work.focus.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Schema(description = "Saved focus session")
public record FocusSessionResponse(
    @Schema(description = "Session ID")
    UUID id,
    @Schema(description = "Session start", example = "2026-10-28T01:00:00Z")
    Instant startedAt,
    @Schema(description = "Session end", example = "2026-10-28T01:50:00Z")
    Instant endedAt,
    @Schema(description = "Duration in seconds", example = "3000")
    int durationSec,
    @Schema(description = "Duration in minutes", example = "50")
    int durationMin,
    @Schema(description = "Session date", example = "2026-10-28")
    LocalDate date) {
}
