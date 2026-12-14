package com.hyperdata.proms.module.collaboration.notification.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.SecurityContextHelper;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.collaboration.notification.dto.DecideNotificationRequest;
import com.hyperdata.proms.module.collaboration.notification.dto.InboxFilterRequest;
import com.hyperdata.proms.module.collaboration.notification.dto.InboxPageResult;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationItemResponse;
import com.hyperdata.proms.module.collaboration.notification.dto.ReadAllNotificationsResponse;
import com.hyperdata.proms.module.collaboration.notification.dto.UpdateNotificationRequest;
import com.hyperdata.proms.module.collaboration.notification.service.InboxService;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class InboxController implements InboxApi {

    private final InboxService inboxService;

    @Override
    public RestResponse<List<NotificationItemResponse>> listInbox(
        String type,
        Boolean unreadOnly,
        Boolean snoozed,
        String q,
        LocalDate from,
        LocalDate to,
        String cursor,
        Integer limit) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        InboxFilterRequest filter = new InboxFilterRequest(type, unreadOnly, snoozed, q, from, to, cursor, limit);
        InboxPageResult result = inboxService.listInbox(currentUser, filter);
        return RestResponse.ok(result.items(), result.meta(), Messages.get("inbox.list.retrieved"));
    }

    @Override
    public RestResponse<NotificationItemResponse> updateNotification(
        UUID notificationId,
        UpdateNotificationRequest request) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        NotificationItemResponse updated = inboxService.updateNotification(notificationId, currentUser, request);
        return RestResponse.ok(updated, Messages.get("inbox.notification.updated"));
    }

    @Override
    public RestResponse<ReadAllNotificationsResponse> markAllAsRead() {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        ReadAllNotificationsResponse response = inboxService.markAllAsRead(currentUser);
        return RestResponse.ok(response, Messages.get("inbox.read_all.success"));
    }

    @Override
    public RestResponse<NotificationItemResponse> decideNotification(
        UUID notificationId,
        String idempotencyKey,
        DecideNotificationRequest request) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        NotificationItemResponse response = inboxService.decideNotification(
            notificationId, currentUser, idempotencyKey, request);
        String messageKey = "approved".equals(response.approval().decision())
            ? "inbox.decision.approved"
            : "inbox.decision.rejected";
        return RestResponse.ok(response, Messages.get(messageKey));
    }
}
