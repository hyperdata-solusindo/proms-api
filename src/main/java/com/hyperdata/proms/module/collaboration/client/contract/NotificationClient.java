package com.hyperdata.proms.module.collaboration.client.contract;

import com.hyperdata.proms.module.collaboration.client.dto.NotificationUnreadSummaryDto;
import java.util.UUID;

public interface NotificationClient {

    NotificationUnreadSummaryDto getUnreadSummary(UUID userId);
}
