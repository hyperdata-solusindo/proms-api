package com.hyperdata.proms.module.collaboration.notification.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.module.collaboration.notification.dto.DecideNotificationRequest;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationItemResponse;
import com.hyperdata.proms.module.collaboration.notification.dto.ReadAllNotificationsResponse;
import com.hyperdata.proms.module.collaboration.notification.dto.UpdateNotificationRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Tag(name = "Inbox", description = "Inbox notifications and approval decisions")
@RequestMapping("/api/v1/inbox")
public interface InboxApi {

    @Operation(
        summary = "List inbox notifications",
        description = "Returns keyset-paginated inbox notifications with unread and type counters")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Inbox notifications retrieved"),
        @ApiResponse(responseCode = "422", description = "Invalid filter or cursor")
    })
    @GetMapping
    RestResponse<List<NotificationItemResponse>> listInbox(
        @Parameter(description = "Notification type filter or 'all'") @RequestParam(required = false)
        String type,
        @Parameter(description = "Unread only flag") @RequestParam(required = false)
        Boolean unreadOnly,
        @Parameter(description = "Snoozed only flag") @RequestParam(required = false)
        Boolean snoozed,
        @Parameter(description = "Search query") @RequestParam(required = false)
        String q,
        @Parameter(description = "Start date (YYYY-MM-DD)")
        @RequestParam(required = false)
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate from,
        @Parameter(description = "End date (YYYY-MM-DD)")
        @RequestParam(required = false)
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate to,
        @Parameter(description = "Keyset pagination cursor") @RequestParam(required = false)
        String cursor,
        @Parameter(description = "Page size (1..100)") @RequestParam(required = false)
        Integer limit);

    @Operation(
        summary = "Update notification state",
        description = "Marks a notification as read/unread, archived, or snoozed")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Notification updated"),
        @ApiResponse(responseCode = "404", description = "Notification not found"),
        @ApiResponse(responseCode = "422", description = "Empty patch payload")
    })
    @PatchMapping("/{notificationId}")
    RestResponse<NotificationItemResponse> updateNotification(
        @PathVariable
        UUID notificationId,
        @RequestBody
        UpdateNotificationRequest request);

    @Operation(
        summary = "Mark all notifications as read",
        description = "Marks all active unread notifications for current user as read")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "All notifications marked as read")
    })
    @PostMapping("/read-all")
    RestResponse<ReadAllNotificationsResponse> markAllAsRead();

    @Operation(summary = "Decide approval notification", description = "Approves or rejects an approval notification")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Decision recorded"),
        @ApiResponse(responseCode = "403", description = "User is not allowed to decide"),
        @ApiResponse(responseCode = "404", description = "Notification not found"),
        @ApiResponse(responseCode = "409", description = "Approval already decided"),
        @ApiResponse(responseCode = "422", description = "Invalid decision or missing rejection reason")
    })
    @PostMapping("/{notificationId}/decision")
    RestResponse<NotificationItemResponse> decideNotification(
        @PathVariable
        UUID notificationId,
        @RequestHeader(value = "Idempotency-Key", required = false)
        String idempotencyKey,
        @RequestBody
        DecideNotificationRequest request);
}
