package com.hyperdata.proms.module.chat.channel.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import com.hyperdata.proms.module.chat.channel.constant.ChatChannelScope;
import com.hyperdata.proms.module.chat.channel.constant.ChatChannelType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Request payload to create a new chat channel")
public record CreateChannelRequest(
    @Schema(description = "Channel name", example = "engineering")
    String name,
    @Schema(description = "Channel description", example = "Engineering team channel")
    String description,
    @Schema(description = "Channel topic", example = "Architecture & releases")
    String topic,
    @Schema(description = "Channel scope (workspace, board)", example = "workspace")
    String scope,
    @Schema(description = "Channel type (public, private)", example = "public")
    String type,
    @Schema(description = "Board ID (required if scope is board)", example = "0195a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5c")
    UUID boardId,
    @Schema(description = "Optional workstream ID", example = "0195a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5d")
    UUID workstreamId) {

    public static final Validator<CreateChannelRequest> VALIDATOR = ValidatorBuilder.<CreateChannelRequest>of()
        .constraint(CreateChannelRequest::name, "name", c -> c.notBlank().lessThanOrEqual(100))
        .constraint(CreateChannelRequest::description, "description", c -> c.lessThanOrEqual(500))
        .constraint(CreateChannelRequest::topic, "topic", c -> c.lessThanOrEqual(255))
        .constraint(
            CreateChannelRequest::scope,
            "scope",
            c -> c.oneOf(java.util.List.of(ChatChannelScope.WORKSPACE, ChatChannelScope.BOARD)))
        .constraint(
            CreateChannelRequest::type,
            "type",
            c -> c.oneOf(java.util.List.of(ChatChannelType.PUBLIC, ChatChannelType.PRIVATE)))
        .constraintOnTarget(
            req -> !ChatChannelScope.BOARD.equals(req.scope()) || req.boardId() != null,
            "boardId",
            "boardId.required",
            "boardId is required when scope is board")
        .build();
}
