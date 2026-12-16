package com.hyperdata.proms.module.workspace.client.contract;

import com.hyperdata.proms.module.workspace.client.dto.WorkspaceMemberDto;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface WorkspaceMemberClient {

    List<WorkspaceMemberDto> findMembersByIds(Collection<UUID> userIds);

    List<WorkspaceMemberDto> search(String q, UUID tenantId, int limit);
}
