package com.hyperdata.proms.module.identity.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Profil user yang sedang login (API-61, API-62)")
public record UserProfileResponse(
    @Schema(description = "UUID user")
    UUID id,
    @Schema(description = "Email user", example = "budi@example.com")
    String email,
    @Schema(description = "Nama lengkap", example = "Budi Santoso")
    String fullName,
    @Schema(description = "URL avatar", example = "https://cdn.example.com/avatars/budi.png")
    String avatarUrl,
    @Schema(description = "Locale bahasa", example = "id")
    String locale,
    @Schema(description = "Zona waktu", example = "Asia/Jakarta")
    String timezone) {
}
