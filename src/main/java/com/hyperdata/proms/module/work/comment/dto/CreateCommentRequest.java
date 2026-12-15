package com.hyperdata.proms.module.work.comment.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import am.ik.yavi.core.ViolationMessage;
import com.hyperdata.proms.module.work.comment.constant.CommentVisibility;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

@Schema(description = "Payload pengiriman komentar baru (API-21)")
public record CreateCommentRequest(
    @Schema(description = "Dokumen editor TipTap/ProseMirror JSON", requiredMode = Schema.RequiredMode.REQUIRED)
    Map<String, Object> body,

    @Schema(
        description = "Visibilitas komentar (internal atau client; default internal untuk member, client untuk guest)",
        example = CommentVisibility.INTERNAL,
        allowableValues = {
            CommentVisibility.INTERNAL, CommentVisibility.CLIENT})
    String visibility){

    public static final Validator<CreateCommentRequest> validator = ValidatorBuilder.<CreateCommentRequest>of()
        .constraintOnObject(CreateCommentRequest::body, "body", c -> c
            .notNull()
            .message("Isi komentar wajib diisi")
            .predicate(
                b -> b == null || !b.isEmpty(),
                ViolationMessage.of("body.empty", "Isi komentar tidak boleh kosong")))
        .constraint(CreateCommentRequest::visibility, "visibility", c -> c
            .predicate(
                v -> v == null || CommentVisibility.ALL.contains(v),
                ViolationMessage.of(
                    "visibility.invalid",
                    "Visibility tidak valid. Pilihan: " + String.join(", ", CommentVisibility.ALL))))
        .build();
}
