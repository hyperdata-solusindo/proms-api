package com.hyperdata.proms.module.collaboration.notification.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationSettingsResponse;
import com.hyperdata.proms.module.collaboration.notification.dto.UpdateNotificationSettingsRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

@Tag(name = "Notification Settings", description = "Personal notification preferences and test dispatch")
@RequestMapping("/api/v1/me/notification-settings")
public interface NotificationSettingsApi {

    @Operation(summary = "Get notification settings", description = "Returns current user's notification preferences")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Settings retrieved")
    })
    @GetMapping
    RestResponse<NotificationSettingsResponse> getSettings();

    @Operation(
        summary = "Update notification settings",
        description = "Partially updates current user's notification preferences")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Settings updated"),
        @ApiResponse(responseCode = "409", description = "Stale version"),
        @ApiResponse(responseCode = "422", description = "Invalid settings payload"),
        @ApiResponse(responseCode = "428", description = "If-Match header required")
    })
    @PatchMapping
    RestResponse<NotificationSettingsResponse> updateSettings(
        @RequestBody
        UpdateNotificationSettingsRequest request);

    @Operation(
        summary = "Send test notification",
        description = "Dispatches a test notification (rate limited 1x/minute)")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Test notification sent"),
        @ApiResponse(responseCode = "429", description = "Rate limit exceeded")
    })
    @PostMapping("/test")
    RestResponse<Void> sendTestNotification();
}
