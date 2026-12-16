package com.hyperdata.proms.module.collaboration.realtime.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Pusher/Reverb authorization request")
public record BroadcastingAuthRequest(
    @Schema(description = "Socket ID from the realtime client", example = "123456.7890123")
    String socketId,
    @Schema(
        description = "Private channel name",
        example = "private-tenant.0191a2b3-c4d5-7e6f-8a7b-9c0d1e2f3a44.user.0192f3e4-5a6b-7c7d-8e9f-0a1b2c3d4e55")
    String channelName) {

    public static final Validator<BroadcastingAuthRequest> VALIDATOR = ValidatorBuilder.<BroadcastingAuthRequest>of()
        .constraint(BroadcastingAuthRequest::socketId, "socket_id", c -> c.notBlank().lessThanOrEqual(255))
        .constraint(BroadcastingAuthRequest::channelName, "channel_name", c -> c.notBlank().lessThanOrEqual(255))
        .build();
}
