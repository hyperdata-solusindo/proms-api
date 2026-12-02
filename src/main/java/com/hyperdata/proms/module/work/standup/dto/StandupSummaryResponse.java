package com.hyperdata.proms.module.work.standup.dto;

public record StandupSummaryResponse(
    int submitted,
    int late,
    int missing,
    int exempt) {
}
