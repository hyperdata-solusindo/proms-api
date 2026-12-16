package com.hyperdata.proms.module.work.search.dto;

import com.hyperdata.proms.module.work.client.dto.TaskSearchHitDto;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

@Schema(description = "Global search response")
public record SearchResponse(
    @Schema(description = "Exact task match when q looks like KEY-NUMBER")
    TaskSearchHitDto exactTask,
    @Schema(description = "Search results")
    List<SearchResult> results) {

    @Schema(description = "One global search result")
    public record SearchResult(
        @Schema(description = "Result type", example = "task")
        String type,
        @Schema(description = "Result ID")
        UUID id,
        @Schema(description = "Result title", example = "Integrasi sensor suhu")
        String title,
        @Schema(description = "Result subtitle", example = "NB-12 · Nusa Bioscience")
        String subtitle) {
    }
}
