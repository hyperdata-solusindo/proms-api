package com.hyperdata.proms.module.collaboration.notification.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.collaboration.notification.constant.NotificationSettingDefaults;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

@Schema(description = "Partial update payload for user notification preferences")
public record UpdateNotificationSettingsRequest(
    @Schema(description = "Play sound on new notifications", example = "true")
    Boolean sound,
    @Schema(description = "Show desktop push notifications", example = "false")
    Boolean desktop,
    @Schema(description = "Per-type notification toggles")
    Map<String, Boolean> types,
    QuietHoursDto quietHours,
    @Schema(description = "Mute notifications on weekends", example = "true")
    Boolean muteWeekends) {

    public static Validator<UpdateNotificationSettingsRequest> validator() {
        return ValidatorBuilder.<UpdateNotificationSettingsRequest>of()
            .constraintOnTarget(
                req -> req.sound() != null
                    || req.desktop() != null
                    || req.types() != null
                    || req.quietHours() != null
                    || req.muteWeekends() != null,
                "body",
                "notification.settings.empty_patch",
                Messages.get("notification.settings.empty_patch"))
            .constraintOnTarget(
                req -> req.quietHours() == null
                    || ((req.quietHours().from() == null
                        || NotificationSettingDefaults.TIME_PATTERN.matcher(req.quietHours().from()).matches())
                        && (req.quietHours().to() == null
                            || NotificationSettingDefaults.TIME_PATTERN.matcher(req.quietHours().to()).matches())),
                "quietHours",
                "notification.settings.invalid_quiet_hours",
                Messages.get("notification.settings.invalid_quiet_hours"))
            .build();
    }
}
