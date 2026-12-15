package com.hyperdata.proms.module.work.attachment.dto;

import com.hyperdata.proms.module.work.client.dto.TaskUserDto;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Representasi lampiran pada task (API-24 / API-25)")
public record AttachmentItemResponse(
    @Schema(description = "UUID lampiran")
    UUID id,
    @Schema(description = "Nama file", example = "foto-panel.jpg")
    String fileName,
    @Schema(description = "MIME type", example = "image/jpeg")
    String mimeType,
    @Schema(description = "Ukuran file dalam byte (maks 25 MB)", example = "482113")
    long sizeBytes,
    @Schema(description = "URL unduh sementara (berlaku 5 menit)")
    String downloadUrl,
    @Schema(description = "Pengunggah")
    TaskUserDto uploadedBy,
    @Schema(description = "Waktu unggah", format = "date-time")
    Instant createdAt) {
}
