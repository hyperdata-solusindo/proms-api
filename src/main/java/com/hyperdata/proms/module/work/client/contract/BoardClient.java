package com.hyperdata.proms.module.work.client.contract;

import com.hyperdata.proms.module.work.client.dto.BoardPermissionDto;
import com.hyperdata.proms.module.work.client.dto.BoardSearchHitDto;
import com.hyperdata.proms.module.work.client.dto.BoardSummaryDto;
import com.hyperdata.proms.module.work.client.dto.BoardTaskCreationContextDto;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface BoardClient {

    boolean hasAccess(UUID boardId, UUID userId);

    Optional<BoardPermissionDto> getPermission(UUID boardId, UUID userId);

    void validateForTaskCreation(UUID boardId, UUID workstreamId, UUID columnId);

    Optional<BoardSummaryDto> findById(UUID boardId);

    List<BoardSummaryDto> findByIds(Collection<UUID> boardIds);

    Map<UUID, BoardPermissionDto> getPermissions(Collection<UUID> boardIds, UUID userId);

    Map<UUID, String> getColumnCategories(Collection<UUID> boardIds);

    Map<UUID, String> getColumnNames(Collection<UUID> boardIds);

    Map<UUID, String> getWorkstreamNames(Collection<UUID> boardIds);

    Map<UUID, String> getMilestoneNames(Collection<UUID> boardIds);

    BoardTaskCreationContextDto resolveTaskCreationContext(UUID boardId, UUID userId, UUID workstreamId, UUID columnId);

    Optional<Map<String, Object>> findSavedViewFilters(UUID boardId, UUID viewId, UUID userId);

    Set<UUID> findMemberUserIds(UUID boardId);

    Set<UUID> findAccessibleBoardIds(UUID userId);

    Optional<BoardSearchHitDto> findByKey(String key);

    List<BoardSearchHitDto> search(String q, Collection<UUID> boardIds, int limit);
}
