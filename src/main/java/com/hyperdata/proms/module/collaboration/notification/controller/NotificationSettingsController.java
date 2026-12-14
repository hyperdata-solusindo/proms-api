package com.hyperdata.proms.module.collaboration.notification.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.SecurityContextHelper;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationSettingsResponse;
import com.hyperdata.proms.module.collaboration.notification.dto.UpdateNotificationSettingsRequest;
import com.hyperdata.proms.module.collaboration.notification.service.NotificationSettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class NotificationSettingsController implements NotificationSettingsApi {

    private final NotificationSettingsService notificationSettingsService;

    @Override
    public RestResponse<NotificationSettingsResponse> getSettings() {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.ok(
            notificationSettingsService.getSettings(currentUser),
            Messages.get("notification.settings.retrieved"));
    }

    @Override
    public RestResponse<NotificationSettingsResponse> updateSettings(UpdateNotificationSettingsRequest request) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.ok(
            notificationSettingsService.updateSettings(currentUser, request),
            Messages.get("notification.settings.updated"));
    }

    @Override
    public RestResponse<Void> sendTestNotification() {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        notificationSettingsService.sendTestNotification(currentUser);
        return RestResponse.ok(null, Messages.get("notification.test.sent"));
    }
}
