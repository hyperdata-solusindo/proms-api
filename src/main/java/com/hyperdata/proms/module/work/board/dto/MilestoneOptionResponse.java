package com.hyperdata.proms.module.work.board.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Opsi ringkas milestone untuk selectbox")
public record MilestoneOptionResponse(
    @Schema(description = "UUID milestone", example = "0193a1f2-7c4e-7b8a-9d10-2f3e4a5b6c90")
    UUID id,
    @Schema(description = "Nama milestone", example = "Phase 1 Launch")
    String name) {
}
