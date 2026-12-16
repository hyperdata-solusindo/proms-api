package com.hyperdata.proms.module.workspace.client.impl;

import com.hyperdata.proms.module.identity.client.contract.UserClient;
import com.hyperdata.proms.module.workspace.client.contract.WorkspaceMemberClient;
import com.hyperdata.proms.module.workspace.client.dto.WorkspaceMemberDto;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class WorkspaceMemberClientImpl implements WorkspaceMemberClient {

    private final UserClient userClient;

    @Override
    public List<WorkspaceMemberDto> findMembersByIds(Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        return userClient.findSummariesByIds(userIds)
            .stream()
            .map(user -> new WorkspaceMemberDto(user.id(), user.name(), user.email(), user.avatarUrl()))
            .toList();
    }

    @Override
    public List<WorkspaceMemberDto> search(String q, UUID tenantId, int limit) {
        return userClient.searchActiveByTenant(q, tenantId, limit)
            .stream()
            .map(user -> new WorkspaceMemberDto(user.id(), user.name(), user.email(), user.avatarUrl()))
            .toList();
    }
}
