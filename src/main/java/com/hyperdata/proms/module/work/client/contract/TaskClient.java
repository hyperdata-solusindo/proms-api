package com.hyperdata.proms.module.work.client.contract;

import com.hyperdata.proms.module.work.client.dto.TaskMetricsDto;
import com.hyperdata.proms.module.work.client.dto.TaskRefDto;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface TaskClient {

    Map<UUID, TaskMetricsDto> getBoardTaskMetrics(Collection<UUID> boardIds);

    Map<UUID, Long> getColumnTaskCounts(UUID boardId);

    void unassignUserFromBoardTasks(UUID boardId, UUID userId);

    List<TaskRefDto> findRefsByIds(Collection<UUID> taskIds);
}
