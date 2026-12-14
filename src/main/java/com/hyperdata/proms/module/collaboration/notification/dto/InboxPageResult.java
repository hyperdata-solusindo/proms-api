package com.hyperdata.proms.module.collaboration.notification.dto;

import java.util.List;

public record InboxPageResult(
    List<NotificationItemResponse> items,
    InboxMetaResponse meta) {
}
