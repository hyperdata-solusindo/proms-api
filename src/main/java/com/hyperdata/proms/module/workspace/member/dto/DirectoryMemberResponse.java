package com.hyperdata.proms.module.workspace.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Directory member summary")
public record DirectoryMemberResponse(
    @Schema(description = "User ID", example = "0195a1b2-3c4d-7e8f-9a0b-1c2d3e4f5a6b")
    UUID id,
    @Schema(description = "Full name", example = "Budi Santoso")
    String name,
    @Schema(description = "Email address", example = "budi@example.com")
    String email,
    @Schema(description = "Avatar URL", example = "https://cdn.example.com/avatars/budi.png")
    String avatarUrl) {
}
