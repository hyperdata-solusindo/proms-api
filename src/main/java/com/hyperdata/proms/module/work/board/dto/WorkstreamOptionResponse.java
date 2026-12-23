package com.hyperdata.proms.module.work.board.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Opsi ringkas workstream untuk selectbox")
public record WorkstreamOptionResponse(
    @Schema(description = "UUID workstream", example = "0193a1f2-7c4e-7b8a-9d10-2f3e4a5b6c7d")
    UUID id,
    @Schema(description = "Nama workstream", example = "Backend API")
    String name,
    @Schema(description = "Warna badge workstream", example = "#3B82F6")
    String color,
    @Schema(description = "Urutan posisi workstream", example = "0")
    Integer position) {
}
