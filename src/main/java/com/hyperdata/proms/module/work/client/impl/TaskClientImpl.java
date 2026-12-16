package com.hyperdata.proms.module.work.client.impl;

import com.hyperdata.proms.common.util.Lookups;
import com.hyperdata.proms.module.work.board.entity.Board;
import com.hyperdata.proms.module.work.board.entity.BoardColumn;
import com.hyperdata.proms.module.work.board.repository.BoardColumnRepository;
import com.hyperdata.proms.module.work.board.repository.BoardRepository;
import com.hyperdata.proms.module.work.client.contract.TaskClient;
import com.hyperdata.proms.module.work.client.dto.TaskBoardColumnCountDto;
import com.hyperdata.proms.module.work.client.dto.TaskColumnCountDto;
import com.hyperdata.proms.module.work.client.dto.TaskMetricsDto;
import com.hyperdata.proms.module.work.client.dto.TaskRefDto;
import com.hyperdata.proms.module.work.client.dto.TaskSearchHitDto;
import com.hyperdata.proms.module.work.task.entity.Task;
import com.hyperdata.proms.module.work.task.repository.TaskAssigneeRepository;
import com.hyperdata.proms.module.work.task.repository.TaskRepository;
import com.hyperdata.proms.module.work.task.repository.TaskSearchProjection;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TaskClientImpl implements TaskClient {

    private static final String CATEGORY_NOT_STARTED = "not_started";
    private static final String CATEGORY_IN_PROGRESS = "in_progress";
    private static final String CATEGORY_BLOCKED = "blocked";
    private static final String CATEGORY_DONE = "done";

    private final TaskRepository taskRepository;
    private final TaskAssigneeRepository taskAssigneeRepository;
    private final BoardRepository boardRepository;
    private final BoardColumnRepository boardColumnRepository;

    @Override
    public Map<UUID, TaskMetricsDto> getBoardTaskMetrics(Collection<UUID> boardIds) {
        if (boardIds == null || boardIds.isEmpty()) {
            return Map.of();
        }
        List<TaskBoardColumnCountDto> counts = taskRepository.countActiveTasksGroupedByBoardAndColumn(boardIds);
        if (counts.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> columnCategories = Lookups.toMap(
            boardColumnRepository.findActiveColumnsByBoardIds(boardIds),
            BoardColumn::getId,
            BoardColumn::getCategory);

        Map<UUID, long[]> bucketsByBoard = new HashMap<>();
        for (TaskBoardColumnCountDto row : counts) {
            long[] buckets = bucketsByBoard.computeIfAbsent(row.boardId(), ignored -> new long[4]);
            String category = columnCategories.get(row.columnId());
            if (CATEGORY_NOT_STARTED.equals(category)) {
                buckets[0] += row.count();
            } else if (CATEGORY_IN_PROGRESS.equals(category)) {
                buckets[1] += row.count();
            } else if (CATEGORY_BLOCKED.equals(category)) {
                buckets[2] += row.count();
            } else if (CATEGORY_DONE.equals(category)) {
                buckets[3] += row.count();
            }
        }

        Map<UUID, TaskMetricsDto> result = new HashMap<>();
        for (Map.Entry<UUID, long[]> entry : bucketsByBoard.entrySet()) {
            long[] b = entry.getValue();
            long todo = b[0];
            long doing = b[1];
            long blocked = b[2];
            long done = b[3];
            long total = todo + doing + blocked + done;
            long active = total - done;
            int progressPct = total > 0 ? (int) Math.round((done * 100.0) / total) : 0;
            result.put(entry.getKey(), new TaskMetricsDto(todo, doing, blocked, done, total, active, progressPct));
        }
        return result;
    }

    @Override
    public Map<UUID, Long> getColumnTaskCounts(UUID boardId) {
        if (boardId == null) {
            return Map.of();
        }
        return Lookups.toMap(
            taskRepository.countActiveTasksGroupedByColumn(boardId),
            TaskColumnCountDto::columnId,
            TaskColumnCountDto::count);
    }

    @Override
    @Transactional
    public void unassignUserFromBoardTasks(UUID boardId, UUID userId) {
        if (boardId == null || userId == null) {
            return;
        }
        taskAssigneeRepository.unassignUserFromBoardTasks(boardId, userId);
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

    @Override
    public List<TaskSearchHitDto> search(String q, Collection<UUID> boardIds, int limit) {
        if (q == null || q.isBlank() || boardIds == null || boardIds.isEmpty() || limit <= 0) {
            return List.of();
        }
        return taskRepository.searchActiveByQuery(q, boardIds, limit)
            .stream()
            .map(this::toHit)
            .toList();
    }

    @Override
    public Optional<TaskSearchHitDto> findByBoardAndNumber(UUID boardId, Integer number) {
        if (boardId == null || number == null) {
            return Optional.empty();
        }
        Optional<Task> task = taskRepository.findActiveByBoardAndNumber(boardId, number);
        if (task.isEmpty()) {
            return Optional.empty();
        }
        Optional<Board> board = boardRepository.findActiveByIds(Set.of(boardId))
            .stream()
            .findFirst();
        if (board.isEmpty()) {
            return Optional.empty();
        }
        Task found = task.get();
        Board parent = board.get();
        return Optional.of(new TaskSearchHitDto(
            found.getId(),
            parent.getKey() + "-" + found.getNumber(),
            found.getTitle(),
            parent.getName()));
    }

    private TaskSearchHitDto toHit(TaskSearchProjection projection) {
        return new TaskSearchHitDto(
            projection.getId(),
            projection.getKey(),
            projection.getTitle(),
            projection.getBoardName());
    }
}
