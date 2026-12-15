package com.hyperdata.proms.module.work.comment.controller;

import com.hyperdata.proms.common.exception.ValidationException;
import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.SecurityContextHelper;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.work.comment.dto.CommentCursorResponse;
import com.hyperdata.proms.module.work.comment.dto.CommentResponse;
import com.hyperdata.proms.module.work.comment.dto.CreateCommentRequest;
import com.hyperdata.proms.module.work.comment.service.CommentService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class CommentController implements CommentApi {

    private final CommentService commentService;

    @Override
    public RestResponse<List<CommentResponse>> listComments(UUID taskId, String cursor, Integer limit) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        CommentCursorResponse<CommentResponse> page = commentService.listComments(taskId, currentUser, cursor, limit);
        return RestResponse.ok(page.items(), page.meta(), Messages.get("comment.list.retrieved"));
    }

    @Override
    public RestResponse<CommentResponse> createComment(
        UUID taskId,
        String idempotencyKey,
        CreateCommentRequest request) {
        CreateCommentRequest.validator.validate(request).throwIfInvalid(ValidationException::new);
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.created(
            commentService.createComment(taskId, currentUser, request),
            Messages.get("comment.created.success"));
    }
}
