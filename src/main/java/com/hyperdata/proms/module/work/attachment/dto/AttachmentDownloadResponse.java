package com.hyperdata.proms.module.work.attachment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "URL unduh sementara lampiran (API-26)")
public record AttachmentDownloadResponse(
    @Schema(description = "Pre-signed atau signed download URL")
    String url,
    @Schema(description = "Waktu kedaluwarsa URL", format = "date-time")
    Instant expiresAt) {
}
