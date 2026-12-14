package com.hyperdata.proms.module.collaboration.notification.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.collaboration.notification.constant.NotificationDecision;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Approval decision payload for an approval notification")
public record DecideNotificationRequest(
    @Schema(description = "Decision: approved or rejected", example = "approved")
    String decision,
    @Schema(description = "Required reason when decision is rejected", example = "Budget exceeded")
    String reason) {

    public static Validator<DecideNotificationRequest> validator() {
        return ValidatorBuilder.<DecideNotificationRequest>of()
            .constraint(DecideNotificationRequest::decision, "decision",
                c -> c.notBlank()
                    .predicate(NotificationDecision.ALLOWED_DECISIONS::contains,
                        "inbox.error.invalid_decision", Messages.get("inbox.error.invalid_decision")))
            .constraintOnTarget(
                req -> !NotificationDecision.REJECTED.equals(req.decision())
                    || (req.reason() != null && !req.reason().isBlank()),
                "reason",
                "inbox.error.reason_required",
                Messages.get("inbox.error.reason_required"))
            .build();
    }
}
