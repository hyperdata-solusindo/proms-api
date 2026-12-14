package com.hyperdata.proms.module.chat.client.dto;

import java.time.Instant;

public record ChatChannelMembershipDto(boolean isMember, Instant clearedAt) {
}
