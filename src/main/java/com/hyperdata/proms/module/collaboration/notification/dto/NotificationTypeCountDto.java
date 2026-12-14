package com.hyperdata.proms.module.collaboration.notification.dto;

public record NotificationTypeCountDto(String type, long unreadCount, long totalCount) {
}
