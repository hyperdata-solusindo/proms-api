package com.hyperdata.proms.module.chat.client.impl;

import com.hyperdata.proms.module.chat.channel.repository.ChatChannelMemberRepository;
import com.hyperdata.proms.module.chat.client.contract.ChatChannelClient;
import com.hyperdata.proms.module.chat.client.dto.ChatChannelMembershipDto;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class ChatChannelClientImpl implements ChatChannelClient {

    private final ChatChannelMemberRepository memberRepository;

    @Override
    @Transactional(readOnly = true)
    public ChatChannelMembershipDto getMembership(UUID channelId, UUID userId, UUID tenantId) {
        return memberRepository
            .findActiveMembership(channelId, userId, tenantId)
            .map(m -> new ChatChannelMembershipDto(true, m.getClearedAt()))
            .orElse(new ChatChannelMembershipDto(false, null));
    }
}
