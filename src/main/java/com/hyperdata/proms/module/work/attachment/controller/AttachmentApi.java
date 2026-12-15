package com.hyperdata.proms.module.work.attachment.controller;

import com.hyperdata.proms.common.docs.annotation.ApiResponseNotFound;
import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.module.work.attachment.dto.AttachmentDownloadResponse;
import com.hyperdata.proms.module.work.attachment.dto.AttachmentItemResponse;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.multipart.MultipartFile;

@Tag(
    name = "Tasks",
    description = "Task saya, detail task, pembaruan, pemindahan kolom, lampiran, dan riwayat aktivitas")
@RequestMapping("/api/v1")
public interface AttachmentApi {

    @Operation(summary = "Daftar Lampiran Task", description = "API-24. Mengambil daftar lampiran aktif milik task.")
    @ApiResponse(responseCode = "200", description = "Daftar lampiran berhasil diambil")
    @ApiResponseNotFound
    @GetMapping("/tasks/{taskId}/attachments")
    RestResponse<List<AttachmentItemResponse>> listAttachments(
        @Parameter(description = "UUID task", required = true)
        @PathVariable("taskId")
        UUID taskId);

    @Operation(
        summary = "Unggah Lampiran Task",
        description = "API-25. Mengunggah file lampiran multipart ke task (maksimal 25 MB).")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Lampiran berhasil diunggah"),
        @ApiResponse(
            responseCode = "403",
            description = "FORBIDDEN_ATTACHMENT_UPLOAD: viewer/guest tidak boleh mengunggah lampiran",
            content = @Content(schema = @Schema(implementation = RestResponse.class))),
        @ApiResponse(
            responseCode = "409",
            description = "BOARD_ARCHIVED",
            content = @Content(schema = @Schema(implementation = RestResponse.class))),
        @ApiResponse(
            responseCode = "422",
            description = "BR-TS-05: file kosong, melebihi 25 MB, ekstensi berbahaya, atau MIME tidak diizinkan",
            content = @Content(schema = @Schema(implementation = RestResponse.class)))
    })
    @ApiResponseNotFound
    @PostMapping(value = "/tasks/{taskId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    RestResponse<AttachmentItemResponse> uploadAttachment(
        @Parameter(description = "UUID task", required = true)
        @PathVariable("taskId")
        UUID taskId,
        @Parameter(description = "Idempotency key opsional", required = false)
        @RequestHeader(value = "Idempotency-Key", required = false)
        String idempotencyKey,
        @RequestPart("file")
        MultipartFile file);

    @Operation(
        summary = "Link Unduh Lampiran",
        description = "API-26. Mengembalikan URL unduh sementara yang berlaku selama 5 menit.")
    @ApiResponse(responseCode = "200", description = "Link unduh berhasil dibuat")
    @ApiResponseNotFound
    @GetMapping("/attachments/{attachmentId}/download")
    RestResponse<AttachmentDownloadResponse> getDownloadUrl(
        @Parameter(description = "UUID lampiran", required = true)
        @PathVariable("attachmentId")
        UUID attachmentId);

    @Operation(
        summary = "Hapus Lampiran",
        description = "API-69. Melakukan soft-delete lampiran dan menghapus file fisik setelah transaksi commit.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Lampiran berhasil dihapus"),
        @ApiResponse(
            responseCode = "403",
            description = "FORBIDDEN_TASK_EDIT: bukan pengunggah atau PM/Admin/Owner",
            content = @Content(schema = @Schema(implementation = RestResponse.class))),
        @ApiResponse(
            responseCode = "409",
            description = "BOARD_ARCHIVED / STALE_VERSION",
            content = @Content(schema = @Schema(implementation = RestResponse.class)))
    })
    @ApiResponseNotFound
    @DeleteMapping("/attachments/{attachmentId}")
    RestResponse<Void> deleteAttachment(
        @Parameter(description = "UUID lampiran", required = true)
        @PathVariable("attachmentId")
        UUID attachmentId,
        @Parameter(description = "Versi ETag opsional", required = false)
        @RequestHeader(value = "If-Match", required = false)
        String ifMatch);

    @Hidden
    @GetMapping("/attachments/content")
    ResponseEntity<InputStreamResource> streamSignedContent(
        @RequestParam("key")
        String key,
        @RequestParam("name")
        String name,
        @RequestParam("mime")
        String mime,
        @RequestParam("expires")
        long expires,
        @RequestParam("sig")
        String sig);
}
