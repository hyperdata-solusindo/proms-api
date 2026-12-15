package com.hyperdata.proms.module.work.comment.controller;

import com.hyperdata.proms.common.docs.annotation.ApiResponseNotFound;
import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.module.work.comment.dto.CommentResponse;
import com.hyperdata.proms.module.work.comment.dto.CreateCommentRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

@Tag(
    name = "Tasks",
    description = "Task saya, detail task, pembaruan, pemindahan kolom, komentar, dan riwayat aktivitas")
@RequestMapping("/api/v1/tasks/{taskId}/comments")
public interface CommentApi {

    @Operation(
        summary = "Daftar Komentar Task",
        description = "API-20. Mengambil komentar task terbaru dulu dengan cursor keyset. Guest hanya melihat komentar client.")
    @ApiResponse(responseCode = "200", description = "Daftar komentar berhasil diambil")
    @ApiResponseNotFound
    @GetMapping
    RestResponse<List<CommentResponse>> listComments(
        @Parameter(description = "UUID task", required = true)
        @PathVariable("taskId")
        UUID taskId,
        @Parameter(description = "Cursor halaman berikutnya dari meta.nextCursor")
        @RequestParam(value = "cursor", required = false)
        String cursor,
        @Parameter(description = "Jumlah item per halaman (default 20, maks 100)", example = "20")
        @RequestParam(value = "limit", required = false)
        Integer limit);

    @Operation(
        summary = "Kirim Komentar Task",
        description = "API-21. Mengirim komentar TipTap/ProseMirror JSON, mengekstrak mention & referensi task, serta mencatat aktivitas.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Komentar terkirim"),
        @ApiResponse(
            responseCode = "403",
            description = "FORBIDDEN_TASK_COMMENT / FORBIDDEN_INTERNAL_COMMENT",
            content = @Content(schema = @Schema(implementation = RestResponse.class))),
        @ApiResponse(
            responseCode = "409",
            description = "BOARD_ARCHIVED",
            content = @Content(schema = @Schema(implementation = RestResponse.class))),
        @ApiResponse(
            responseCode = "422",
            description = "VALIDATION: isi komentar kosong atau visibilitas tidak valid",
            content = @Content(schema = @Schema(implementation = RestResponse.class)))
    })
    @ApiResponseNotFound
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    RestResponse<CommentResponse> createComment(
        @Parameter(description = "UUID task", required = true)
        @PathVariable("taskId")
        UUID taskId,
        @Parameter(description = "Idempotency key opsional", required = false)
        @RequestHeader(value = "Idempotency-Key", required = false)
        String idempotencyKey,
        @RequestBody
        CreateCommentRequest request);
}
