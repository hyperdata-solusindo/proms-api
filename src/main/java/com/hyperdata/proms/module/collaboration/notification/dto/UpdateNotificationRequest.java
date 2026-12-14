package com.hyperdata.proms.module.collaboration.notification.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import com.hyperdata.proms.common.util.Messages;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Optional;

@Schema(description = "Partial update payload for a single notification")
public record UpdateNotificationRequest(
    @Schema(description = "Mark notification as read/unread", example = "true")
    Boolean read,
    @Schema(description = "Archive/unarchive notification", example = "false")
    Boolean archived,
    @Schema(description = "Snooze until timestamp; pass null explicitly to cancel snooze")
    Optional<Instant> snoozedUntil) {

    public static Validator<UpdateNotificationRequest> validator() {
        return ValidatorBuilder.<UpdateNotificationRequest>of()
            .constraintOnTarget(
                req -> req.read() != null || req.archived() != null || req.snoozedUntil() != null,
                "body",
                "inbox.error.patch_empty",
                Messages.get("inbox.error.patch_empty"))
            .build();
    }
}
