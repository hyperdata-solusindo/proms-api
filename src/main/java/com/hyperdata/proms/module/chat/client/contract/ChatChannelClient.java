package com.hyperdata.proms.module.chat.client.contract;

import com.hyperdata.proms.module.chat.client.dto.ChatChannelMembershipDto;
import java.util.UUID;

public interface ChatChannelClient {

    ChatChannelMembershipDto getMembership(UUID channelId, UUID userId, UUID tenantId);
}
