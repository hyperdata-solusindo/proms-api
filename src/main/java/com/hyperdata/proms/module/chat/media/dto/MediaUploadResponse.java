package com.hyperdata.proms.module.chat.media.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Metadata attachment hasil upload media chat")
public record MediaUploadResponse(
    @Schema(description = "ID attachment (UUIDv7)", example = "0195a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5b")
    UUID id,
    @Schema(description = "Nama file asli", example = "design-mockup.png")
    String fileName,
    @Schema(description = "MIME type file", example = "image/png")
    String mimeType,
    @Schema(description = "Ukuran file dalam bytes", example = "245760")
    long sizeBytes,
    @Schema(description = "Storage key terisolasi per tenant", example = "0195a1b2-.../chat/2026/12/uuid.png")
    String storageKey,
    @Schema(description = "ID pengguna yang mengunggah", example = "0195a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5c")
    UUID uploadedBy,
    @Schema(description = "Waktu unggah (UTC)", example = "2026-12-14T15:30:00Z")
    Instant createdAt) {
}
