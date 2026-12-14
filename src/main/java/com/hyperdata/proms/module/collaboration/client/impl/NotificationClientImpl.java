package com.hyperdata.proms.module.collaboration.client.impl;

import com.hyperdata.proms.module.collaboration.client.contract.NotificationClient;
import com.hyperdata.proms.module.collaboration.client.dto.NotificationUnreadSummaryDto;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationTypeCountDto;
import com.hyperdata.proms.module.collaboration.notification.repository.NotificationRepository;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NotificationClientImpl implements NotificationClient {

    private final NotificationRepository notificationRepository;

    @Override
    public NotificationUnreadSummaryDto getUnreadSummary(UUID userId) {
        if (userId == null) {
            return new NotificationUnreadSummaryDto(0L, 0L, Map.of());
        }
        List<NotificationTypeCountDto> counts = notificationRepository.countActiveByRecipientGroupedByType(userId);
        long totalUnread = 0L;
        Map<String, Long> typeCounts = new LinkedHashMap<>();
        for (NotificationTypeCountDto count : counts) {
            totalUnread += count.unreadCount();
            typeCounts.put(count.type(), count.unreadCount());
        }
        long snoozed = notificationRepository.countSnoozedByRecipient(userId, Instant.now());
        return new NotificationUnreadSummaryDto(totalUnread, snoozed, typeCounts);
    }
}
