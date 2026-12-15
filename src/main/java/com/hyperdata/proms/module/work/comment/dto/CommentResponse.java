package com.hyperdata.proms.module.work.comment.dto;

import com.hyperdata.proms.common.docs.annotation.VersionEpochSchema;
import com.hyperdata.proms.module.work.client.dto.TaskUserDto;
import com.hyperdata.proms.module.work.comment.constant.CommentVisibility;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Representasi komentar task")
public record CommentResponse(
    @Schema(description = "UUID komentar")
    UUID id,
    @Schema(description = "UUID task")
    UUID taskId,
    @Schema(description = "Penulis komentar")
    TaskUserDto author,
    @Schema(description = "Dokumen editor TipTap/ProseMirror JSON")
    Map<String, Object> body,
    @Schema(description = "Representasi teks polos hasil ekstraksi server", example = "@Fariz siap, aku cek sore ini")
    String bodyText,
    @Schema(
        description = "Visibilitas komentar",
        example = CommentVisibility.INTERNAL,
        allowableValues = {
            CommentVisibility.INTERNAL, CommentVisibility.CLIENT})
    String visibility,
    @Schema(description = "Daftar user yang di-mention dalam komentar")
    List<TaskUserDto> mentions,
    @Schema(description = "Waktu terakhir diedit", format = "date-time")
    Instant editedAt,
    @Schema(description = "Waktu dibuat", format = "date-time")
    Instant createdAt,
    @VersionEpochSchema
    Instant version){
}
