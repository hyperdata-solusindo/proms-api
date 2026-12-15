package com.hyperdata.proms.module.work.comment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Satu halaman komentar dengan cursor halaman berikutnya")
public record CommentCursorResponse<T>(
    @Schema(description = "Daftar komentar pada halaman ini")
    List<T> items,
    @Schema(
        description = "Cursor halaman berikutnya; null bila halaman terakhir",
        example = "MTczMjA3NTIwMDAwMHwwMTkz...")
    String nextCursor) {

    @Schema(description = "Metadata paging cursor")
    public record Meta(
        @Schema(description = "Cursor halaman berikutnya; null bila halaman terakhir")
        String nextCursor) {
    }

    public Meta meta() {
        return new Meta(nextCursor);
    }
}
