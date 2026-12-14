package com.hyperdata.proms.module.work.client.impl;

import com.hyperdata.proms.common.response.PageResponse;
import com.hyperdata.proms.common.util.Lookups;
import com.hyperdata.proms.module.work.board.entity.Board;
import com.hyperdata.proms.module.work.board.repository.BoardRepository;
import com.hyperdata.proms.module.work.client.contract.TaskClient;
import com.hyperdata.proms.module.work.client.dto.BoardTaskFilterDto;
import com.hyperdata.proms.module.work.client.dto.CreateTaskCommand;
import com.hyperdata.proms.module.work.client.dto.TaskCreatedDto;
import com.hyperdata.proms.module.work.client.dto.TaskMetricsDto;
import com.hyperdata.proms.module.work.client.dto.TaskRefDto;
import com.hyperdata.proms.module.work.client.dto.TaskSummaryDto;
import com.hyperdata.proms.module.work.task.entity.Task;
import com.hyperdata.proms.module.work.task.repository.TaskRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TaskClientImpl implements TaskClient {

    private final TaskRepository taskRepository;
    private final BoardRepository boardRepository;

    @Override
    public PageResponse<TaskSummaryDto> getTasksByBoard(UUID boardId, BoardTaskFilterDto filter) {
        return new PageResponse<>(List.of(), 0, 20, 0, 0, true, true);
    }

    @Override
    public TaskCreatedDto createTask(UUID boardId, CreateTaskCommand command) {
        return new TaskCreatedDto(
            UUID.randomUUID(),
            command.boardKey() + "-1",
            command.title(),
            command.columnId(),
            command.workstreamId(),
            Instant.now());
    }

    @Override
    public Map<UUID, TaskMetricsDto> getBoardTaskMetrics(Collection<UUID> boardIds) {
        return Map.of();
    }

    @Override
    public Map<UUID, Long> getColumnTaskCounts(UUID boardId) {
        return Map.of();
    }

    @Override
    public void unassignUserFromBoardTasks(UUID boardId, UUID userId) {
        // Stub implementation for modular monolith client boundary
    }

    @Override
    public List<TaskRefDto> findRefsByIds(Collection<UUID> taskIds) {
        if (taskIds == null || taskIds.isEmpty()) {
            return List.of();
        }
        List<Task> tasks = taskRepository.findActiveByIds(taskIds);
        if (tasks.isEmpty()) {
            return List.of();
        }
        Set<UUID> boardIds = Lookups.extractIds(tasks, Task::getBoardId);
        Map<UUID, String> boardKeys = boardIds.isEmpty()
            ? Map.of()
            : Lookups.toMap(boardRepository.findActiveByIds(boardIds), Board::getId, Board::getKey);

        return tasks.stream()
            .map(task -> {
                String boardKey = boardKeys.get(task.getBoardId());
                String key = boardKey != null ? boardKey + "-" + task.getNumber() : String.valueOf(task.getNumber());
                return new TaskRefDto(task.getId(), key, task.getTitle());
            })
            .toList();
    }
}
