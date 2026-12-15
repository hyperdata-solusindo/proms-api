package com.hyperdata.proms.module.collaboration.notification.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import com.hyperdata.proms.module.collaboration.notification.constant.NotificationLimits;
import com.hyperdata.proms.module.collaboration.notification.constant.NotificationType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

@Schema(description = "Query filter for inbox notifications")
public record InboxFilterRequest(
    @Schema(description = "Notification type filter or 'all'", example = "all")
    String type,
    @Schema(description = "Filter unread notifications only", example = "true")
    Boolean unreadOnly,
    @Schema(description = "Filter snoozed notifications only", example = "false")
    Boolean snoozed,
    @Schema(description = "Search text inside notification payload", example = "budget")
    String q,
    @Schema(description = "Start date (inclusive)", example = "2026-12-01")
    LocalDate from,
    @Schema(description = "End date (inclusive)", example = "2026-12-15")
    LocalDate to,
    @Schema(description = "Opaque keyset pagination cursor")
    String cursor,
    @Schema(description = "Page size (1..100)", example = "20")
    Integer limit) {

    public static Validator<InboxFilterRequest> validator() {
        return ValidatorBuilder.<InboxFilterRequest>of()
            .constraint(InboxFilterRequest::type, "type",
                c -> c.predicateNullable(t -> t == null || NotificationType.FILTER_VALUES.contains(t),
                    "inbox.filter.invalid_type", "Invalid notification type filter"))
            .constraint(InboxFilterRequest::limit, "limit",
                c -> c.predicateNullable(l -> l == null
                    || (l >= NotificationLimits.MIN_LIMIT && l <= NotificationLimits.MAX_LIMIT),
                    "inbox.filter.invalid_limit", "Limit must be between 1 and 100"))
            .constraintOnTarget(req -> req.from() == null || req.to() == null || !req.from().isAfter(req.to()),
                "from", "inbox.filter.invalid_date_range", "from date must not be after to date")
            .build();
    }
}
