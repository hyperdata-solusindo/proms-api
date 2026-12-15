# Penyelarasan Path Kontrak API v1.1 (`Board`, `Task`, `Chat Channel`) & Wiring `TaskClient` Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Menyelaraskan seluruh endpoint Board, Task, dan Chat Channel ke path Kontrak API Mobile PROMS v1.1 (`API-50`, `API-44`, `API-14`, `API-19`, `API-04`, `API-73`), menggantikan stub `TaskClientImpl` dan `ChatClientImpl` dengan implementasi nyata, serta membersihkan rute dan DTO mati.

**Architecture:** Menggunakan pendekatan *Resource-Owned Service Direct* + *Slim `TaskClient`* pada 2-Layer Modular Monolith: `API-14` (`GET /api/v1/tasks`) dan `API-19` (`POST /api/v1/tasks`) langsung ditangani `TaskController` → `TaskService` via `BoardClient`; `API-44` (`GET /api/v1/chat/channels?boardId=`) ditangani `ChatChannelController` → `ChatChannelService` via `BoardClient.hasAccess`; `API-50` (`GET /api/v1/workflow-templates`) dipindah ke `WorkflowTemplateController`; sementara `TaskClientImpl` mengimplementasikan metrik board, hitungan kolom, dan unassign member secara nyata.

**Tech Stack:** Java 21, Spring Boot 4.1.x, Spring Data JPA + Specifications, MapStruct, YAVI, JUnit 5 + Mockito + MockMvc (`standaloneSetup`), ArchUnit, Spotless, Maven (`./mvnw`).

**Spec:** [`docs/superpowers/specs/2026-12-15-board-task-path-alignment-design.md`](../specs/2026-12-15-board-task-path-alignment-design.md)

**GitHub Issues:** Epic [#14](https://github.com/hyperdata-solusindo/proms-api/issues/14) | Sub-issues [#15](https://github.com/hyperdata-solusindo/proms-api/issues/15), [#16](https://github.com/hyperdata-solusindo/proms-api/issues/16), [#17](https://github.com/hyperdata-solusindo/proms-api/issues/17), [#18](https://github.com/hyperdata-solusindo/proms-api/issues/18)

## Global Constraints

- **2-Layer Modular Monolith**: Cross-domain calls (`chat` ↔ `work`) MUST go strictly through `client/contract/*Client.java` and `client/dto/*.java` (`ArchitectureTest` enforces this).
- **DTO Immutability**: Every DTO in `..dto..` MUST be a Java 21 `record`. Never return JPA `@Entity` from Controllers or Client Contracts.
- **Entity Rules**: Never use `@Data`; UUID primary keys MUST use `@UuidGenerator(style = UuidGenerator.Style.VERSION_7)`.
- **JPA 3-Level Query Rules**: Level 1 derived methods MUST NOT contain `OrderBy`, `DeletedAt`, or >1 `And`. Soft-delete (`deletedAt IS NULL`) and sorting MUST use Level 2 `@Query` Java Text Blocks or Level 3 `JpaSpecificationExecutor`. Never return `Object[]` or `List<Object[]>`.
- **Zero Magic Strings & i18n**: Use domain constant classes (`TaskCategory`, `TaskPriority`, `TaskErrorCode`, `BoardStatus`, `BoardMemberRole`, `ChatChannelScope`, `CommonErrorCode`) and `Messages.get(...)`.
- **Git Rule**: Never run `git commit` or `git push` automatically. Format code with `./mvnw spotless:apply`.

---

### Task 1: Implementasi Nyata `TaskClientImpl` (Metrics, Column Counts, Unassign)

**Files:**
- Modify: `src/main/java/com/hyperdata/proms/module/work/client/impl/TaskClientImpl.java`
- Test: `src/test/java/com/hyperdata/proms/module/work/client/TaskClientImplTest.java`

**Interfaces:**
- Consumes: `TaskRepository.countActiveTasksGroupedByBoardAndColumn(Collection<UUID>)`, `TaskRepository.countActiveTasksGroupedByColumn(UUID)`, `TaskAssigneeRepository.unassignUserFromBoardTasks(UUID, UUID)`, `BoardColumnRepository.findActiveColumnsByBoardIds(Collection<UUID>)`
- Produces: Real `TaskClientImpl#getBoardTaskMetrics`, `getColumnTaskCounts`, `unassignUserFromBoardTasks`

- [ ] **Step 1: Write failing tests in `TaskClientImplTest`**

Add tests for `getBoardTaskMetrics`, `getColumnTaskCounts`, and `unassignUserFromBoardTasks` (keeping existing stub tests temporarily until Task 7 cleans up `getTasksByBoard`/`createTask`):

```java
// Add mocks in TaskClientImplTest:
@Mock
private TaskAssigneeRepository taskAssigneeRepository;

@Mock
private BoardColumnRepository boardColumnRepository;

@Test
@DisplayName("GIVEN active tasks across categories WHEN getBoardTaskMetrics THEN returns aggregated metrics per board")
void givenActiveTasksAcrossCategories_whenGetBoardTaskMetrics_thenReturnsAggregatedMetrics() {
    UUID boardId = UUID.randomUUID();
    UUID todoColId = UUID.randomUUID();
    UUID doingColId = UUID.randomUUID();
    UUID blockedColId = UUID.randomUUID();
    UUID doneColId = UUID.randomUUID();

    BoardColumn todoCol = new BoardColumn();
    todoCol.setId(todoColId);
    todoCol.setBoardId(boardId);
    todoCol.setCategory(TaskCategory.NOT_STARTED);

    BoardColumn doingCol = new BoardColumn();
    doingCol.setId(doingColId);
    doingCol.setBoardId(boardId);
    doingCol.setCategory(TaskCategory.IN_PROGRESS);

    BoardColumn blockedCol = new BoardColumn();
    blockedCol.setId(blockedColId);
    blockedCol.setBoardId(boardId);
    blockedCol.setCategory(TaskCategory.BLOCKED);

    BoardColumn doneCol = new BoardColumn();
    doneCol.setId(doneColId);
    doneCol.setBoardId(boardId);
    doneCol.setCategory(TaskCategory.DONE);

    given(boardColumnRepository.findActiveColumnsByBoardIds(Set.of(boardId)))
        .willReturn(List.of(todoCol, doingCol, blockedCol, doneCol));
    given(taskRepository.countActiveTasksGroupedByBoardAndColumn(Set.of(boardId)))
        .willReturn(List.of(
            new TaskBoardColumnCountDto(boardId, todoColId, 2L),
            new TaskBoardColumnCountDto(boardId, doingColId, 3L),
            new TaskBoardColumnCountDto(boardId, blockedColId, 1L),
            new TaskBoardColumnCountDto(boardId, doneColId, 4L)));

    Map<UUID, TaskMetricsDto> metrics = taskClient.getBoardTaskMetrics(Set.of(boardId));

    assertThat(metrics).containsKey(boardId);
    TaskMetricsDto dto = metrics.get(boardId);
    assertThat(dto.todo()).isEqualTo(2L);
    assertThat(dto.doing()).isEqualTo(3L);
    assertThat(dto.blocked()).isEqualTo(1L);
    assertThat(dto.done()).isEqualTo(4L);
    assertThat(dto.total()).isEqualTo(10L);
    assertThat(dto.active()).isEqualTo(6L);
    assertThat(dto.progressPct()).isEqualTo(40);
}

@Test
@DisplayName("GIVEN active tasks in columns WHEN getColumnTaskCounts THEN returns column count map")
void givenActiveTasksInColumns_whenGetColumnTaskCounts_thenReturnsCountMap() {
    UUID boardId = UUID.randomUUID();
    UUID col1 = UUID.randomUUID();
    UUID col2 = UUID.randomUUID();

    given(taskRepository.countActiveTasksGroupedByColumn(boardId))
        .willReturn(List.of(new TaskColumnCountDto(col1, 5L), new TaskColumnCountDto(col2, 2L)));

    Map<UUID, Long> result = taskClient.getColumnTaskCounts(boardId);

    assertThat(result).containsEntry(col1, 5L).containsEntry(col2, 2L);
}

@Test
@DisplayName("GIVEN boardId and userId WHEN unassignUserFromBoardTasks THEN delegates to TaskAssigneeRepository")
void givenBoardAndUser_whenUnassignUserFromBoardTasks_thenDelegatesToRepository() {
    UUID boardId = UUID.randomUUID();
    UUID userId = UUID.randomUUID();

    taskClient.unassignUserFromBoardTasks(boardId, userId);

    org.mockito.Mockito.verify(taskAssigneeRepository).unassignUserFromBoardTasks(boardId, userId);
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `rtk ./mvnw test -Dtest="TaskClientImplTest"`
Expected: FAIL (`metrics` empty / repository not invoked).

- [ ] **Step 3: Implement real `getBoardTaskMetrics`, `getColumnTaskCounts`, and `unassignUserFromBoardTasks` in `TaskClientImpl.java`**

```java
package com.hyperdata.proms.module.work.client.impl;

import com.hyperdata.proms.common.response.PageResponse;
import com.hyperdata.proms.common.util.Lookups;
import com.hyperdata.proms.module.work.board.entity.Board;
import com.hyperdata.proms.module.work.board.entity.BoardColumn;
import com.hyperdata.proms.module.work.board.repository.BoardColumnRepository;
import com.hyperdata.proms.module.work.board.repository.BoardRepository;
import com.hyperdata.proms.module.work.client.contract.TaskClient;
import com.hyperdata.proms.module.work.client.dto.BoardTaskFilterDto;
import com.hyperdata.proms.module.work.client.dto.CreateTaskCommand;
import com.hyperdata.proms.module.work.client.dto.TaskBoardColumnCountDto;
import com.hyperdata.proms.module.work.client.dto.TaskColumnCountDto;
import com.hyperdata.proms.module.work.client.dto.TaskCreatedDto;
import com.hyperdata.proms.module.work.client.dto.TaskMetricsDto;
import com.hyperdata.proms.module.work.client.dto.TaskRefDto;
import com.hyperdata.proms.module.work.client.dto.TaskSummaryDto;
import com.hyperdata.proms.module.work.task.constant.TaskCategory;
import com.hyperdata.proms.module.work.task.entity.Task;
import com.hyperdata.proms.module.work.task.repository.TaskAssigneeRepository;
import com.hyperdata.proms.module.work.task.repository.TaskRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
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

    private static final double PERCENT_SCALE = 100.0;

    private final TaskRepository taskRepository;
    private final TaskAssigneeRepository taskAssigneeRepository;
    private final BoardRepository boardRepository;
    private final BoardColumnRepository boardColumnRepository;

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
        if (boardIds == null || boardIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> columnCategories = Lookups.toMap(
            boardColumnRepository.findActiveColumnsByBoardIds(boardIds),
            BoardColumn::getId,
            BoardColumn::getCategory);
        List<TaskBoardColumnCountDto> counts = taskRepository.countActiveTasksGroupedByBoardAndColumn(boardIds);

        Map<UUID, long[]> accumulators = new LinkedHashMap<>();
        for (TaskBoardColumnCountDto row : counts) {
            long[] bucket = accumulators.computeIfAbsent(row.boardId(), ignored -> new long[4]);
            String category = columnCategories.get(row.columnId());
            if (category == null) {
                continue;
            }
            switch (category) {
                case TaskCategory.NOT_STARTED, TaskCategory.TO_DO, TaskCategory.BACKLOG, TaskCategory.READY ->
                    bucket[0] += row.count();
                case TaskCategory.IN_PROGRESS, TaskCategory.REVIEW -> bucket[1] += row.count();
                case TaskCategory.BLOCKED -> bucket[2] += row.count();
                case TaskCategory.DONE -> bucket[3] += row.count();
                default -> {
                    // kategori lain tidak terklasifikasi ke 4 bucket standar
                }
            }
        }

        Map<UUID, TaskMetricsDto> result = new LinkedHashMap<>();
        accumulators.forEach((boardId, bucket) -> {
            long todo = bucket[0];
            long doing = bucket[1];
            long blocked = bucket[2];
            long done = bucket[3];
            long total = todo + doing + blocked + done;
            long active = total - done;
            int progressPct = total == 0 ? 0 : (int) Math.round(done * PERCENT_SCALE / total);
            result.put(boardId, new TaskMetricsDto(todo, doing, blocked, done, total, active, progressPct));
        });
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
}
```

- [ ] **Step 4: Run tests to verify pass**

Run: `rtk ./mvnw test -Dtest="TaskClientImplTest"`
Expected: PASS.

- [ ] **Step 5: Verify deliverable**

Ensure zero raw `Object[]` or unused fields; do not commit yet.

---

### Task 2: Perluasan Kontrak `BoardClient` & Hardening `hasAccess`

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/work/client/dto/BoardTaskCreationContextDto.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/board/repository/BoardSavedViewRepository.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/client/contract/BoardClient.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/client/impl/BoardClientImpl.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/task/constant/TaskErrorCode.java`
- Modify: `src/main/resources/messages/proms/task.properties`, `src/main/resources/messages/proms/task_en.properties`
- Test: `src/test/java/com/hyperdata/proms/module/work/client/BoardClientImplTest.java`

**Interfaces:**
- Produces:
  - `BoardTaskCreationContextDto(UUID boardId, String boardKey, String boardName, UUID columnId, String columnCategory, BoardPermissionDto permission)`
  - `BoardClient#resolveTaskCreationContext(UUID boardId, UUID userId, UUID workstreamId, UUID columnId)`
  - `BoardClient#findSavedViewFilters(UUID boardId, UUID viewId, UUID userId)`
  - `BoardClient#findMemberUserIds(UUID boardId)`
  - `BoardSavedViewRepository#findActiveByIdAndBoardIdAndUserId(UUID id, UUID boardId, UUID userId)`

- [ ] **Step 1: Add error codes & i18n keys needed by `BoardClientImpl` & `TaskService`**

Update `TaskErrorCode.java`:
```java
package com.hyperdata.proms.module.work.task.constant;

public final class TaskErrorCode {

    private TaskErrorCode() {
    }

    public static final String FORBIDDEN_TASK_EDIT = "FORBIDDEN_TASK_EDIT";
    public static final String FORBIDDEN_TASK_CREATE = "FORBIDDEN_TASK_CREATE";
    public static final String COLUMN_NOT_FOUND = "COLUMN_NOT_FOUND";
    public static final String WORKSTREAM_NOT_FOUND = "WORKSTREAM_NOT_FOUND";

}
```

Add to `src/main/resources/messages/proms/task.properties`:
```properties
task.error.workstream_not_found=Workstream tidak ditemukan di board ini
task.error.forbidden_create=Anda tidak memiliki hak untuk membuat task di board ini
task.board_tasks.retrieved=Berhasil mengambil daftar task board
task.created.success={0} dibuat
```

Add to `src/main/resources/messages/proms/task_en.properties`:
```properties
task.error.workstream_not_found=Workstream was not found on this board
task.error.forbidden_create=You are not allowed to create tasks on this board
task.board_tasks.retrieved=Board tasks retrieved successfully
task.created.success={0} created
```

- [ ] **Step 2: Create `BoardTaskCreationContextDto.java` and update `BoardSavedViewRepository.java` & `BoardClient.java`**

`BoardTaskCreationContextDto.java`:
```java
package com.hyperdata.proms.module.work.client.dto;

import java.util.UUID;

public record BoardTaskCreationContextDto(
    UUID boardId,
    String boardKey,
    String boardName,
    UUID columnId,
    String columnCategory,
    BoardPermissionDto permission) {
}
```

Add Level 2 `@Query` to `BoardSavedViewRepository.java`:
```java
    @Query("""
            SELECT v FROM BoardSavedView v
            WHERE v.id = :id
              AND v.boardId = :boardId
              AND v.userId = :userId
        """)
    Optional<BoardSavedView> findActiveByIdAndBoardIdAndUserId(
        @Param("id")
        UUID id,
        @Param("boardId")
        UUID boardId,
        @Param("userId")
        UUID userId);
```

Update `BoardClient.java`:
```java
package com.hyperdata.proms.module.work.client.contract;

import com.hyperdata.proms.module.work.client.dto.BoardPermissionDto;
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

    BoardTaskCreationContextDto resolveTaskCreationContext(
        UUID boardId,
        UUID userId,
        UUID workstreamId,
        UUID columnId);

    Optional<Map<String, Object>> findSavedViewFilters(UUID boardId, UUID viewId, UUID userId);

    Set<UUID> findMemberUserIds(UUID boardId);

    Optional<BoardSummaryDto> findById(UUID boardId);

    List<BoardSummaryDto> findByIds(Collection<UUID> boardIds);

    Map<UUID, BoardPermissionDto> getPermissions(Collection<UUID> boardIds, UUID userId);

    Map<UUID, String> getColumnCategories(Collection<UUID> boardIds);
}
```

- [ ] **Step 3: Write failing tests in `BoardClientImplTest.java`**

Update `givenMemberExists_whenHasAccess_thenReturnsTrue` to stub `boardRepository.findActiveById(boardId)` as active, and add unit tests for:
- `givenSoftDeletedBoard_whenHasAccess_thenReturnsFalse`
- `givenValidActiveBoardAndNullColumnId_whenResolveTaskCreationContext_thenPicksFirstColumn`
- `givenNonMember_whenResolveTaskCreationContext_thenThrowsBoardNotFound`
- `givenArchivedBoard_whenResolveTaskCreationContext_thenThrowsConflict`
- `givenViewerMember_whenResolveTaskCreationContext_thenThrowsForbiddenTaskCreate`
- `givenMissingWorkstream_whenResolveTaskCreationContext_thenThrowsWorkstreamNotFound`
- `givenSavedViewExists_whenFindSavedViewFilters_thenReturnsFiltersMap`
- `givenBoardWithMembersAndOwner_whenFindMemberUserIds_thenReturnsCombinedSet`

```java
// Add mock in BoardClientImplTest:
@Mock
private BoardSavedViewRepository boardSavedViewRepository;

@Test
@DisplayName("GIVEN member exists on active board WHEN hasAccess THEN returns true")
void givenMemberExists_whenHasAccess_thenReturnsTrue() {
    UUID boardId = UUID.randomUUID();
    UUID userId = UUID.randomUUID();
    Board board = new Board();
    board.setId(boardId);
    board.setOwnerId(UUID.randomUUID());
    BoardMember member = new BoardMember();

    given(boardRepository.findActiveById(boardId)).willReturn(Optional.of(board));
    given(boardMemberRepository.findByBoardIdAndUserId(boardId, userId)).willReturn(Optional.of(member));

    boolean result = boardClient.hasAccess(boardId, userId);

    assertThat(result).isTrue();
}

@Test
@DisplayName("GIVEN soft-deleted board WHEN hasAccess THEN returns false")
void givenSoftDeletedBoard_whenHasAccess_thenReturnsFalse() {
    UUID boardId = UUID.randomUUID();
    UUID userId = UUID.randomUUID();
    given(boardRepository.findActiveById(boardId)).willReturn(Optional.empty());

    assertThat(boardClient.hasAccess(boardId, userId)).isFalse();
}

@Test
@DisplayName("GIVEN active board and null columnId WHEN resolveTaskCreationContext THEN picks first active column")
void givenActiveBoardAndNullColumnId_whenResolveTaskCreationContext_thenPicksFirstColumn() {
    UUID boardId = UUID.randomUUID();
    UUID userId = UUID.randomUUID();
    UUID workstreamId = UUID.randomUUID();
    UUID firstColId = UUID.randomUUID();

    Board board = new Board();
    board.setId(boardId);
    board.setKey("NB");
    board.setName("Nusa Bioscience");
    board.setOwnerId(userId);
    board.setStatus(BoardStatus.ACTIVE);

    BoardColumn col1 = new BoardColumn();
    col1.setId(firstColId);
    col1.setCategory("not_started");

    given(boardRepository.findActiveById(boardId)).willReturn(Optional.of(board));
    given(boardMemberRepository.findByBoardIdAndUserId(boardId, userId)).willReturn(Optional.empty());
    given(workstreamRepository.findActiveWorkstreamById(workstreamId, boardId))
        .willReturn(Optional.of(new Workstream()));
    given(boardColumnRepository.findActiveColumnsByBoardId(boardId)).willReturn(List.of(col1));

    BoardTaskCreationContextDto ctx = boardClient.resolveTaskCreationContext(boardId, userId, workstreamId, null);

    assertThat(ctx.boardId()).isEqualTo(boardId);
    assertThat(ctx.boardKey()).isEqualTo("NB");
    assertThat(ctx.columnId()).isEqualTo(firstColId);
    assertThat(ctx.columnCategory()).isEqualTo("not_started");
    assertThat(ctx.permission().isOwner()).isTrue();
}

@Test
@DisplayName("GIVEN viewer member WHEN resolveTaskCreationContext THEN throws FORBIDDEN_TASK_CREATE")
void givenViewerMember_whenResolveTaskCreationContext_thenThrowsForbiddenTaskCreate() {
    UUID boardId = UUID.randomUUID();
    UUID userId = UUID.randomUUID();
    UUID workstreamId = UUID.randomUUID();

    Board board = new Board();
    board.setId(boardId);
    board.setOwnerId(UUID.randomUUID());
    board.setStatus(BoardStatus.ACTIVE);

    BoardMember viewer = new BoardMember();
    viewer.setRole(BoardMemberRole.VIEWER);
    viewer.setIsOwner(false);

    given(boardRepository.findActiveById(boardId)).willReturn(Optional.of(board));
    given(boardMemberRepository.findByBoardIdAndUserId(boardId, userId)).willReturn(Optional.of(viewer));

    assertThatThrownBy(() -> boardClient.resolveTaskCreationContext(boardId, userId, workstreamId, null))
        .isInstanceOf(BusinessException.class)
        .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
            .isEqualTo(TaskErrorCode.FORBIDDEN_TASK_CREATE));
}
```

- [ ] **Step 4: Run test to verify failure**

Run: `rtk ./mvnw test -Dtest="BoardClientImplTest"`
Expected: FAIL (method not implemented).

- [ ] **Step 5: Implement methods in `BoardClientImpl.java`**

```java
    private final BoardRepository boardRepository;
    private final BoardMemberRepository boardMemberRepository;
    private final BoardColumnRepository boardColumnRepository;
    private final WorkstreamRepository workstreamRepository;
    private final BoardSavedViewRepository boardSavedViewRepository;

    @Override
    public boolean hasAccess(UUID boardId, UUID userId) {
        if (boardId == null || userId == null) {
            return false;
        }
        Optional<Board> boardOpt = boardRepository.findActiveById(boardId);
        if (boardOpt.isEmpty()) {
            return false;
        }
        return boardOpt.get().getOwnerId().equals(userId)
            || boardMemberRepository.findByBoardIdAndUserId(boardId, userId).isPresent();
    }

    @Override
    public BoardTaskCreationContextDto resolveTaskCreationContext(
        UUID boardId,
        UUID userId,
        UUID workstreamId,
        UUID columnId) {
        Board board = boardRepository.findActiveById(boardId)
            .orElseThrow(() -> new ResourceNotFoundException(
                CommonErrorCode.BOARD_NOT_FOUND,
                Messages.get("task.error.board_not_found")));

        boolean isOwner = board.getOwnerId().equals(userId);
        Optional<BoardMember> memberOpt = boardMemberRepository.findByBoardIdAndUserId(boardId, userId);
        if (!isOwner && memberOpt.isEmpty()) {
            throw new ResourceNotFoundException(
                CommonErrorCode.BOARD_NOT_FOUND,
                Messages.get("task.error.board_not_found"));
        }

        if (BoardStatus.ARCHIVED.equalsIgnoreCase(board.getStatus())) {
            throw new BusinessException(
                CommonErrorCode.BOARD_ARCHIVED,
                Messages.get("board.error.archived"),
                HttpStatus.CONFLICT);
        }

        String role = memberOpt.map(BoardMember::getRole)
            .orElse(isOwner ? BoardMemberRole.OWNER : BoardMemberRole.VIEWER);
        boolean memberIsOwner = isOwner || Boolean.TRUE.equals(memberOpt.map(BoardMember::getIsOwner).orElse(false));

        if (!memberIsOwner
            && (BoardMemberRole.VIEWER.equalsIgnoreCase(role) || BoardMemberRole.GUEST.equalsIgnoreCase(role))) {
            throw new BusinessException(
                TaskErrorCode.FORBIDDEN_TASK_CREATE,
                Messages.get("task.error.forbidden_create"),
                HttpStatus.FORBIDDEN);
        }

        workstreamRepository.findActiveWorkstreamById(workstreamId, boardId)
            .orElseThrow(() -> new ResourceNotFoundException(
                TaskErrorCode.WORKSTREAM_NOT_FOUND,
                Messages.get("task.error.workstream_not_found")));

        BoardColumn column;
        if (columnId != null) {
            column = boardColumnRepository.findActiveColumnById(columnId, boardId)
                .orElseThrow(() -> new ResourceNotFoundException(
                    TaskErrorCode.COLUMN_NOT_FOUND,
                    Messages.get("task.error.column_not_found")));
        } else {
            List<BoardColumn> columns = boardColumnRepository.findActiveColumnsByBoardId(boardId);
            if (columns.isEmpty()) {
                throw new ResourceNotFoundException(
                    TaskErrorCode.COLUMN_NOT_FOUND,
                    Messages.get("task.error.column_not_found"));
            }
            column = columns.getFirst();
        }

        BoardPermissionDto permission = new BoardPermissionDto(
            boardId,
            userId,
            role,
            memberIsOwner,
            board.getStatus());

        return new BoardTaskCreationContextDto(
            board.getId(),
            board.getKey(),
            board.getName(),
            column.getId(),
            column.getCategory(),
            permission);
    }

    @Override
    public Optional<Map<String, Object>> findSavedViewFilters(UUID boardId, UUID viewId, UUID userId) {
        if (boardId == null || viewId == null || userId == null) {
            return Optional.empty();
        }
        return boardSavedViewRepository.findActiveByIdAndBoardIdAndUserId(viewId, boardId, userId)
            .map(BoardSavedView::getFilters);
    }

    @Override
    public Set<UUID> findMemberUserIds(UUID boardId) {
        if (boardId == null) {
            return Set.of();
        }
        Set<UUID> userIds = new LinkedHashSet<>();
        boardRepository.findActiveById(boardId).ifPresent(b -> userIds.add(b.getOwnerId()));
        boardMemberRepository.findByBoardId(boardId).forEach(m -> userIds.add(m.getUserId()));
        return userIds;
    }
```

*(Note: verify `BoardServiceTest` or any other test instantiating `BoardClientImpl` directly; in `BoardClientImplTest`, Mockito `@InjectMocks` injects all `@Mock` fields automatically.)*

- [ ] **Step 6: Run tests to verify pass**

Run: `rtk ./mvnw test -Dtest="BoardClientImplTest,BoardServiceTest"`
Expected: PASS.

- [ ] **Step 7: Verify deliverable**

Ensure `ArchitectureTest` passes: `rtk ./mvnw test -Dtest="ArchitectureTest"`.

---

### Task 3: `API-44` — `GET /api/v1/chat/channels?boardId=` pada `chat.channel`

**Files:**
- Modify: `src/main/java/com/hyperdata/proms/module/chat/channel/repository/ChatChannelRepository.java`
- Modify: `src/main/java/com/hyperdata/proms/module/chat/channel/service/ChatChannelService.java`
- Modify: `src/main/java/com/hyperdata/proms/module/chat/channel/controller/ChatChannelApi.java`
- Modify: `src/main/java/com/hyperdata/proms/module/chat/channel/controller/ChatChannelController.java`
- Test: `src/test/java/com/hyperdata/proms/module/chat/channel/service/ChatChannelServiceTest.java`
- Test: `src/test/java/com/hyperdata/proms/module/chat/channel/controller/ChatChannelControllerTest.java`

**Interfaces:**
- Consumes: `BoardClient#hasAccess(UUID boardId, UUID userId)`
- Produces: `GET /api/v1/chat/channels?boardId={boardId}` returning `RestResponse<List<ChannelResponse>>`

- [ ] **Step 1: Write failing tests in `ChatChannelServiceTest` and `ChatChannelControllerTest`**

In `ChatChannelServiceTest.java` (add `@Mock private BoardClient boardClient;`):
```java
@Test
@DisplayName("Given user is board member, When listChannelsByBoard is called, Then returns board channels")
void listChannelsByBoard_member_returnsBoardChannels() {
    UUID boardId = UUID.randomUUID();
    ChatChannel boardChannel = ChatChannel.builder()
        .id(UUID.randomUUID())
        .tenantId(tenantId)
        .boardId(boardId)
        .name("nb-general")
        .scope(ChatChannelScope.BOARD)
        .type(ChatChannelType.PUBLIC)
        .build();

    when(boardClient.hasAccess(boardId, userId)).thenReturn(true);
    when(channelRepository.findVisibleBoardChannelsForUser(tenantId, userId, boardId, ChatChannelScope.BOARD))
        .thenReturn(List.of(boardChannel));

    List<ChannelResponse> result = service.listChannelsByBoard(tenantId, userId, boardId);

    assertThat(result).hasSize(1);
    assertThat(result.getFirst().boardId()).isEqualTo(boardId);
    assertThat(result.getFirst().name()).isEqualTo("nb-general");
}

@Test
@DisplayName("Given user is not board member, When listChannelsByBoard is called, Then throws BOARD_NOT_FOUND")
void listChannelsByBoard_nonMember_throwsBoardNotFound() {
    UUID boardId = UUID.randomUUID();
    when(boardClient.hasAccess(boardId, userId)).thenReturn(false);

    assertThatThrownBy(() -> service.listChannelsByBoard(tenantId, userId, boardId))
        .isInstanceOf(ResourceNotFoundException.class)
        .satisfies(ex -> assertThat(((ResourceNotFoundException) ex).getErrorCode())
            .isEqualTo(CommonErrorCode.BOARD_NOT_FOUND));

    verify(channelRepository, never()).findVisibleBoardChannelsForUser(any(), any(), any(), any());
}
```

In `ChatChannelControllerTest.java`:
```java
@Test
@DisplayName("GET /api/v1/chat/channels?boardId= returns 200 with board channels")
void listChannelsByBoardId_returns200() throws Exception {
    UUID boardId = UUID.randomUUID();
    ChannelResponse channel = new ChannelResponse(
        UUID.randomUUID(),
        "nb-general",
        "nb-general",
        "",
        "",
        ChatChannelScope.BOARD,
        ChatChannelType.PUBLIC,
        boardId,
        null,
        true,
        false,
        userId,
        Instant.now(),
        Instant.now());

    when(chatChannelService.listChannelsByBoard(eq(tenantId), eq(userId), eq(boardId)))
        .thenReturn(List.of(channel));

    mockMvc.perform(get("/api/v1/chat/channels").param("boardId", boardId.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.statusCode").value(200))
        .andExpect(jsonPath("$.data[0].boardId").value(boardId.toString()))
        .andExpect(jsonPath("$.data[0].name").value("nb-general"));
}
```

- [ ] **Step 2: Run tests to verify failure**

Run: `rtk ./mvnw test -Dtest="ChatChannelServiceTest,ChatChannelControllerTest"`
Expected: FAIL (compile error / method not found).

- [ ] **Step 3: Implement repository query, service method, API interface, and controller**

In `ChatChannelRepository.java`:
```java
    @Query("""
        SELECT c FROM ChatChannel c
        JOIN ChatChannelMember m
          ON m.channelId = c.id
         AND m.tenantId = :tenantId
         AND m.userId = :userId
         AND m.deletedAt IS NULL
         AND m.hiddenAt IS NULL
        WHERE c.tenantId = :tenantId
          AND c.scope = :boardScope
          AND c.boardId = :boardId
          AND c.deletedAt IS NULL
          AND c.isArchived = false
        ORDER BY c.isDefault DESC, c.name ASC
        """)
    List<ChatChannel> findVisibleBoardChannelsForUser(
        @Param("tenantId")
        UUID tenantId,
        @Param("userId")
        UUID userId,
        @Param("boardId")
        UUID boardId,
        @Param("boardScope")
        String boardScope);
```

In `ChatChannelService.java` (inject `private final BoardClient boardClient;`):
```java
    @Transactional(readOnly = true)
    public List<ChannelResponse> listChannelsByBoard(UUID tenantId, UUID userId, UUID boardId) {
        if (!boardClient.hasAccess(boardId, userId)) {
            throw new ResourceNotFoundException(
                CommonErrorCode.BOARD_NOT_FOUND,
                Messages.get("task.error.board_not_found"));
        }
        return channelRepository
            .findVisibleBoardChannelsForUser(tenantId, userId, boardId, ChatChannelScope.BOARD)
            .stream()
            .map(mapper::toResponse)
            .toList();
    }
```

In `ChatChannelApi.java`:
```java
    @Operation(summary = "List active chat channels in the current workspace or for a specific board")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Channels retrieved successfully"),
        @ApiResponse(responseCode = "401", description = "Unauthorized"),
        @ApiResponse(responseCode = "404", description = "BOARD_NOT_FOUND when boardId is inaccessible")
    })
    @GetMapping("/channels")
    RestResponse<List<ChannelResponse>> listChannels(
        @Parameter(description = "Optional Board ID to filter board-scoped chat channels")
        @RequestParam(value = "boardId", required = false)
        UUID boardId);
```

In `ChatChannelController.java`:
```java
    @Override
    public RestResponse<List<ChannelResponse>> listChannels(UUID boardId) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        if (boardId != null) {
            return RestResponse.ok(
                chatChannelService.listChannelsByBoard(currentUser.activeTenantId(), currentUser.userId(), boardId));
        }
        return RestResponse.ok(
            chatChannelService.listChannels(currentUser.activeTenantId(), currentUser.userId()));
    }
```

- [ ] **Step 4: Run tests to verify pass**

Run: `rtk ./mvnw test -Dtest="ChatChannelServiceTest,ChatChannelControllerTest,ArchitectureTest"`
Expected: PASS.

- [ ] **Step 5: Verify deliverable**

Confirm `BoardClient` boundary passes `ArchitectureTest`.

---

### Task 4: Task Entities (`@UuidGenerator(VERSION_7)`), Constants, DTOs (`BoardTasksFilter`, `CreateTaskRequest`), & `TaskMapper`

**Files:**
- Modify: `src/main/java/com/hyperdata/proms/module/work/task/entity/Task.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/task/entity/ChecklistItem.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/task/constant/TaskLimits.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/task/dto/BoardTasksFilter.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/task/dto/CreateTaskRequest.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/task/mapper/TaskMapper.java`
- Create: `src/test/java/com/hyperdata/proms/module/work/task/dto/TaskDtoValidationTest.java`

**Interfaces:**
- Produces:
  - `BoardTasksFilter(UUID boardId, String q, UUID workstreamId, UUID assigneeId, String priority, Boolean overdue, UUID viewId, Integer limit, String cursor)` + `BoardTasksFilter.validator`
  - `CreateTaskRequest` with `UUID boardId` (first field or structured record) and `ChecklistItemInput(String title, Boolean isDone)` + `CreateTaskRequest.validator`

- [ ] **Step 1: Write failing validation tests in `TaskDtoValidationTest.java`**

```java
package com.hyperdata.proms.module.work.task.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TaskDtoValidationTest {

    @Test
    @DisplayName("GIVEN null boardId WHEN validating BoardTasksFilter THEN returns violation")
    void givenNullBoardId_whenValidatingBoardTasksFilter_thenReturnsViolation() {
        BoardTasksFilter filter = new BoardTasksFilter(null, null, null, null, null, null, null, 20, null);
        assertThat(BoardTasksFilter.validator.validate(filter).isValid()).isFalse();
    }

    @Test
    @DisplayName("GIVEN limit over 100 WHEN validating BoardTasksFilter THEN returns violation")
    void givenLimitOver100_whenValidatingBoardTasksFilter_thenReturnsViolation() {
        BoardTasksFilter filter = new BoardTasksFilter(
            UUID.randomUUID(), null, null, null, null, null, null, 101, null);
        assertThat(BoardTasksFilter.validator.validate(filter).isValid()).isFalse();
    }

    @Test
    @DisplayName("GIVEN valid BoardTasksFilter WHEN validating THEN returns valid")
    void givenValidBoardTasksFilter_whenValidating_thenReturnsValid() {
        BoardTasksFilter filter = new BoardTasksFilter(
            UUID.randomUUID(), "sensor", null, null, "high", true, null, 20, null);
        assertThat(BoardTasksFilter.validator.validate(filter).isValid()).isTrue();
    }

    @Test
    @DisplayName("GIVEN null boardId WHEN validating CreateTaskRequest THEN returns violation")
    void givenNullBoardId_whenValidatingCreateTaskRequest_thenReturnsViolation() {
        CreateTaskRequest req = new CreateTaskRequest(
            null, "Task title", UUID.randomUUID(), null, null, null, "medium", null, null,
            List.of(new CreateTaskRequest.ChecklistItemInput("Check 1", false)),
            List.of(new CreateTaskRequest.SubtaskInput("Sub 1")));
        assertThat(CreateTaskRequest.validator.validate(req).isValid()).isFalse();
    }
}
```

- [ ] **Step 2: Run test to verify failure**

Run: `rtk ./mvnw test -Dtest="TaskDtoValidationTest"`
Expected: FAIL (class/constructor not found).

- [ ] **Step 3: Update `Task.java`, `ChecklistItem.java`, `TaskLimits.java`, create `BoardTasksFilter.java`, update `CreateTaskRequest.java` & `TaskMapper.java`**

1. In `Task.java` and `ChecklistItem.java`, add on `@Id`:
```java
    @Id
    @org.hibernate.annotations.UuidGenerator(style = org.hibernate.annotations.UuidGenerator.Style.VERSION_7)
    private UUID id;
```

2. In `TaskLimits.java`, add:
```java
    public static final int BOARD_TASKS_DEFAULT_PAGE_SIZE = 20;
    public static final int BOARD_TASKS_MAX_PAGE_SIZE = 100;
```

3. Create `BoardTasksFilter.java`:
```java
package com.hyperdata.proms.module.work.task.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import am.ik.yavi.core.ViolationMessage;
import com.hyperdata.proms.module.work.task.constant.TaskLimits;
import com.hyperdata.proms.module.work.task.constant.TaskPriority;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Filter daftar task pada board (API-14)")
public record BoardTasksFilter(
    @Schema(
        description = "UUID board yang dibuka",
        example = "0193a0f1-2b3c-7d4e-8f50-6a7b8c9d0e11",
        requiredMode = Schema.RequiredMode.REQUIRED)
    UUID boardId,

    @Schema(description = "Cari judul atau deskripsi task", example = "sensor")
    String q,

    @Schema(description = "Filter workstream", example = "0193a0f1-3c4d-7e5f-8a60-7b8c9d0e1f22")
    UUID workstreamId,

    @Schema(description = "Filter assignee", example = "0192f3e4-5a6b-7c7d-8e9f-0a1b2c3d4e55")
    UUID assigneeId,

    @Schema(
        description = "Prioritas task",
        example = TaskPriority.HIGH,
        allowableValues = {TaskPriority.LOW, TaskPriority.MEDIUM, TaskPriority.HIGH, TaskPriority.URGENT})
    String priority,

    @Schema(description = "Hanya task yang melewati due date", example = "true")
    Boolean overdue,

    @Schema(description = "Terapkan filter custom saved view (API-67)", example = "0193e5f6-5ef6-7617-9c8d-9eafb0c1d2ee")
    UUID viewId,

    @Schema(description = "Jumlah item per halaman (default 20, maks 100)", example = "20", maximum = "100")
    Integer limit,

    @Schema(description = "Cursor halaman berikutnya dari meta.nextCursor", example = "eyJvIjoyMH0")
    String cursor) {

    public static final Validator<BoardTasksFilter> validator = ValidatorBuilder.<BoardTasksFilter>of()
        .constraintOnObject(BoardTasksFilter::boardId, "boardId", c -> c
            .notNull()
            .message("Board wajib dipilih"))
        .constraint(BoardTasksFilter::priority, "priority", c -> c
            .predicate(
                p -> p == null || TaskPriority.ALL.contains(p),
                ViolationMessage.of(
                    "priority.invalid",
                    "Priority tidak valid. Pilihan: " + String.join(", ", TaskPriority.ALL))))
        .constraint(BoardTasksFilter::limit, "limit", c -> c
            .greaterThanOrEqual(1)
            .message("Limit minimal 1")
            .lessThanOrEqual(TaskLimits.BOARD_TASKS_MAX_PAGE_SIZE)
            .message("Limit maksimal " + TaskLimits.BOARD_TASKS_MAX_PAGE_SIZE))
        .build();
}
```

4. Update `CreateTaskRequest.java`:
```java
@Schema(description = "Payload pembuatan task baru (stepper New Task / Quick add)")
public record CreateTaskRequest(
    @Schema(
        description = "UUID board tujuan",
        example = "0193a0f1-2b3c-7d4e-8f50-6a7b8c9d0e11",
        requiredMode = Schema.RequiredMode.REQUIRED)
    UUID boardId,

    @Schema(
        description = "Judul task",
        example = "Ganti kabel sensor",
        maxLength = TaskLimits.TITLE_MAX_LENGTH,
        requiredMode = Schema.RequiredMode.REQUIRED)
    String title,

    @Schema(
        description = "UUID workstream tujuan. Quick add memakai workstream default board",
        example = "0193a1f2-7c4e-7b8a-9d10-2f3e4a5b6c7d",
        requiredMode = Schema.RequiredMode.REQUIRED)
    UUID workstreamId,

    @Schema(
        description = "UUID kolom awal. Kosong = kolom pertama board",
        example = "0193a1f2-7c4e-7b8a-9d10-2f3e4a5b6c80")
    UUID columnId,

    @Schema(description = "Daftar UUID user yang di-assign")
    List<UUID> assigneeIds,

    @Schema(description = "Tanggal jatuh tempo", example = "2026-12-01", format = "date")
    LocalDate dueDate,

    @Schema(
        description = "Prioritas task",
        example = TaskPriority.MEDIUM,
        allowableValues = {
            TaskPriority.LOW, TaskPriority.MEDIUM, TaskPriority.HIGH, TaskPriority.URGENT})
    String priority,

    @Schema(description = "UUID milestone", example = "0193a1f2-7c4e-7b8a-9d10-2f3e4a5b6c81")
    UUID milestoneId,

    @Schema(description = "Dokumen editor deskripsi (format JSON yang sama dengan web)")
    Map<String, Object> description,

    @Schema(description = "Item checklist awal (langkah B3 Instructions)")
    List<ChecklistItemInput> checklists,

    @Schema(description = "Subtask awal (langkah B2 Details)")
    List<SubtaskInput> subtasks) {

    @Schema(description = "Item checklist yang dibuat bersama task")
    public record ChecklistItemInput(
        @Schema(
            description = "Judul item checklist",
            example = "Kalibrasi sensor",
            requiredMode = Schema.RequiredMode.REQUIRED)
        String title,
        @Schema(description = "Status selesai", example = "false")
        Boolean isDone) {
    }

    @Schema(description = "Subtask yang dibuat bersama task")
    public record SubtaskInput(
        @Schema(description = "Judul subtask", example = "Cek konektor", requiredMode = Schema.RequiredMode.REQUIRED)
        String title) {
    }

    private static final Validator<ChecklistItemInput> CHECKLIST_ITEM_VALIDATOR = ValidatorBuilder
        .<ChecklistItemInput>of()
        .constraint(ChecklistItemInput::title, "title", c -> c
            .notBlank()
            .message("Teks checklist wajib diisi")
            .lessThanOrEqual(TaskLimits.TITLE_MAX_LENGTH)
            .message("Teks checklist maksimal " + TaskLimits.TITLE_MAX_LENGTH + " karakter"))
        .build();

    private static final Validator<SubtaskInput> SUBTASK_VALIDATOR = ValidatorBuilder.<SubtaskInput>of()
        .constraint(SubtaskInput::title, "title", c -> c
            .notBlank()
            .message("Judul subtask wajib diisi")
            .lessThanOrEqual(TaskLimits.TITLE_MAX_LENGTH)
            .message("Judul subtask maksimal " + TaskLimits.TITLE_MAX_LENGTH + " karakter"))
        .build();

    public static final Validator<CreateTaskRequest> validator = ValidatorBuilder.<CreateTaskRequest>of()
        .constraintOnObject(CreateTaskRequest::boardId, "boardId", c -> c
            .notNull()
            .message("Board wajib dipilih"))
        .constraint(CreateTaskRequest::title, "title", c -> c
            .notBlank()
            .message("Judul task wajib diisi")
            .lessThanOrEqual(TaskLimits.TITLE_MAX_LENGTH)
            .message("Judul task maksimal " + TaskLimits.TITLE_MAX_LENGTH + " karakter"))
        .constraintOnObject(CreateTaskRequest::workstreamId, "workstreamId", c -> c
            .notNull()
            .message("Workstream wajib dipilih"))
        .constraint(CreateTaskRequest::priority, "priority", c -> c
            .predicate(
                p -> p == null || TaskPriority.ALL.contains(p),
                ViolationMessage.of(
                    "priority.invalid",
                    "Priority tidak valid. Pilihan: " + String.join(", ", TaskPriority.ALL))))
        .forEachIfPresent(CreateTaskRequest::checklists, "checklists", CHECKLIST_ITEM_VALIDATOR)
        .forEachIfPresent(CreateTaskRequest::subtasks, "subtasks", SUBTASK_VALIDATOR)
        .build();
}
```

5. Update `TaskMapper.java` line 50-52 (`toChecklistEntity`):
```java
    @Mapping(target = "title", source = "title")
    @Mapping(target = "done", source = "isDone", defaultValue = "false")
    ChecklistItem toChecklistEntity(CreateTaskRequest.ChecklistItemInput input);
```

- [ ] **Step 4: Run test to verify pass**

Run: `rtk ./mvnw test -Dtest="TaskDtoValidationTest,ArchitectureTest"`
Expected: PASS.

---

### Task 5: `TaskService` — Implementasi `API-14` (`getBoardTasks`) & `API-19` (`createTask`)

**Files:**
- Modify: `src/main/java/com/hyperdata/proms/module/work/task/service/TaskService.java`
- Create: `src/test/java/com/hyperdata/proms/module/work/task/service/TaskServiceTest.java`

**Interfaces:**
- Consumes: `BoardClient#getPermission`, `BoardClient#findSavedViewFilters`, `BoardClient#resolveTaskCreationContext`, `BoardClient#findMemberUserIds`, `BoardClient#getColumnCategories`
- Produces: `TaskService#getBoardTasks(CurrentUser, BoardTasksFilter)` -> `TaskCursorResponse<TaskListItemResponse>`, `TaskService#createTask(CurrentUser, CreateTaskRequest)` -> `TaskDetailResponse`

- [ ] **Step 1: Write failing tests in `TaskServiceTest.java`**

Cover:
- `getBoardTasks`: member accesses board with filters + guest sees only `sharedWithClient` + non-member throws `404 BOARD_NOT_FOUND` + `viewId` applies saved view filters when query param absent.
- `createTask`: happy path saves parent task, assignees, checklists, subtasks, and `CREATED` activity; non-member assignee throws `422 VALIDATION`; viewer throws `403 FORBIDDEN_TASK_CREATE`.

```java
package com.hyperdata.proms.module.work.task.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.exception.CommonErrorCode;
import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.identity.client.contract.UserClient;
import com.hyperdata.proms.module.identity.client.dto.UserSummaryDto;
import com.hyperdata.proms.module.platform.client.contract.TenantClient;
import com.hyperdata.proms.module.platform.client.dto.TenantDetailDto;
import com.hyperdata.proms.module.work.board.constant.BoardMemberRole;
import com.hyperdata.proms.module.work.board.constant.BoardStatus;
import com.hyperdata.proms.module.work.client.contract.BoardClient;
import com.hyperdata.proms.module.work.client.dto.BoardPermissionDto;
import com.hyperdata.proms.module.work.client.dto.BoardSummaryDto;
import com.hyperdata.proms.module.work.client.dto.BoardTaskCreationContextDto;
import com.hyperdata.proms.module.work.task.constant.TaskCategory;
import com.hyperdata.proms.module.work.task.constant.TaskPriority;
import com.hyperdata.proms.module.work.task.dto.BoardTasksFilter;
import com.hyperdata.proms.module.work.task.dto.CreateTaskRequest;
import com.hyperdata.proms.module.work.task.dto.TaskCursorResponse;
import com.hyperdata.proms.module.work.task.dto.TaskDetailResponse;
import com.hyperdata.proms.module.work.task.dto.TaskListItemResponse;
import com.hyperdata.proms.module.work.task.entity.Task;
import com.hyperdata.proms.module.work.task.mapper.TaskMapper;
import com.hyperdata.proms.module.work.task.repository.CheckListItemRepository;
import com.hyperdata.proms.module.work.task.repository.TaskActivityRepository;
import com.hyperdata.proms.module.work.task.repository.TaskAssigneeRepository;
import com.hyperdata.proms.module.work.task.repository.TaskDepedencyRepository;
import com.hyperdata.proms.module.work.task.repository.TaskRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    @Mock
    private TaskRepository taskRepository;
    @Mock
    private TaskAssigneeRepository taskAssigneeRepository;
    @Mock
    private CheckListItemRepository checklistItemRepository;
    @Mock
    private TaskActivityRepository taskActivityRepository;
    @Mock
    private TaskDepedencyRepository taskDependencyRepository;
    @Mock
    private BoardClient boardClient;
    @Mock
    private UserClient userClient;
    @Mock
    private TenantClient tenantClient;
    @Mock
    private EntityManager entityManager;

    private final TaskMapper taskMapper = Mappers.getMapper(TaskMapper.class);
    private TaskService taskService;

    private UUID tenantId;
    private UUID userId;
    private CurrentUser currentUser;

    @BeforeEach
    void setUp() {
        taskService = new TaskService(
            taskRepository,
            taskAssigneeRepository,
            checklistItemRepository,
            taskActivityRepository,
            taskDependencyRepository,
            taskMapper,
            boardClient,
            userClient,
            tenantClient,
            entityManager);
        tenantId = UUID.randomUUID();
        userId = UUID.randomUUID();
        currentUser = new CurrentUser(userId, "user@proms.co.id", tenantId, "member", 1L);
    }

    @Test
    @DisplayName("GIVEN non-member user WHEN getBoardTasks THEN throws BOARD_NOT_FOUND")
    void givenNonMember_whenGetBoardTasks_thenThrowsBoardNotFound() {
        UUID boardId = UUID.randomUUID();
        BoardTasksFilter filter = new BoardTasksFilter(boardId, null, null, null, null, null, null, 20, null);
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.empty());

        assertThatThrownBy(() -> taskService.getBoardTasks(currentUser, filter))
            .isInstanceOf(ResourceNotFoundException.class)
            .satisfies(ex -> assertThat(((ResourceNotFoundException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.BOARD_NOT_FOUND));
    }

    @Test
    @DisplayName("GIVEN accessible board WHEN getBoardTasks THEN returns enriched list items")
    void givenAccessibleBoard_whenGetBoardTasks_thenReturnsEnrichedItems() {
        UUID boardId = UUID.randomUUID();
        UUID colId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        BoardTasksFilter filter = new BoardTasksFilter(boardId, null, null, null, null, null, null, 20, null);

        BoardPermissionDto permission = new BoardPermissionDto(
            boardId, userId, BoardMemberRole.MEMBER, false, BoardStatus.ACTIVE);
        Task task = new Task();
        task.setId(taskId);
        task.setTenantId(tenantId);
        task.setBoardId(boardId);
        task.setColumnId(colId);
        task.setNumber(12);
        task.setTitle("Integrasi sensor");
        task.setPriority(TaskPriority.HIGH);
        task.setUpdatedAt(Instant.now());

        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(permission));
        given(boardClient.getColumnCategories(List.of(boardId))).willReturn(Map.of(colId, TaskCategory.IN_PROGRESS));
        given(tenantClient.getTenantDetail(tenantId))
            .willReturn(Optional.of(new TenantDetailDto(tenantId, "Hyperdata", "hyperdata", "Asia/Jakarta", "active")));
        given(taskRepository.findAll(any(Specification.class), any(Pageable.class)))
            .willReturn(new PageImpl<>(List.of(task)));
        given(boardClient.findById(boardId))
            .willReturn(Optional.of(new BoardSummaryDto(boardId, "NB", "Nusa Bioscience", BoardStatus.ACTIVE)));
        given(taskRepository.countSubtasksGroupedByParentIds(Set.of(taskId))).willReturn(List.of());
        given(taskAssigneeRepository.findAssigneesByTaskIds(Set.of(taskId))).willReturn(List.of());

        TaskCursorResponse<TaskListItemResponse> result = taskService.getBoardTasks(currentUser, filter);

        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().key()).isEqualTo("NB-12");
        assertThat(result.nextCursor()).isNull();
    }

    @Test
    @DisplayName("GIVEN valid CreateTaskRequest WHEN createTask THEN persists task, assignees, checklists, subtasks and activity")
    void givenValidRequest_whenCreateTask_thenPersistsAndReturnsDetail() {
        UUID boardId = UUID.randomUUID();
        UUID workstreamId = UUID.randomUUID();
        UUID columnId = UUID.randomUUID();
        UUID createdTaskId = UUID.randomUUID();

        CreateTaskRequest req = new CreateTaskRequest(
            boardId,
            "Ganti kabel sensor",
            workstreamId,
            columnId,
            List.of(userId),
            LocalDate.now().plusDays(3),
            TaskPriority.MEDIUM,
            null,
            Map.of("type", "doc"),
            List.of(new CreateTaskRequest.ChecklistItemInput("Cek AWG", false)),
            List.of(new CreateTaskRequest.SubtaskInput("Pesan kabel")));

        BoardPermissionDto permission = new BoardPermissionDto(
            boardId, userId, BoardMemberRole.MEMBER, false, BoardStatus.ACTIVE);
        BoardTaskCreationContextDto ctx = new BoardTaskCreationContextDto(
            boardId, "NB", "Nusa Bioscience", columnId, TaskCategory.NOT_STARTED, permission);

        given(boardClient.resolveTaskCreationContext(boardId, userId, workstreamId, columnId)).willReturn(ctx);
        given(boardClient.findMemberUserIds(boardId)).willReturn(Set.of(userId));
        given(taskRepository.findLastPositionInColumn(columnId)).willReturn(Optional.of("a0"));
        given(taskRepository.saveAndFlush(any(Task.class))).willAnswer(inv -> {
            Task t = inv.getArgument(0);
            t.setId(createdTaskId);
            t.setNumber(23);
            return t;
        });
        given(taskRepository.saveAll(anyCollection())).willAnswer(inv -> inv.getArgument(0));
        given(tenantClient.getTenantDetail(tenantId))
            .willReturn(Optional.of(new TenantDetailDto(tenantId, "Hyperdata", "hyperdata", "Asia/Jakarta", "active")));
        given(taskRepository.findActiveSubtasksByParentId(createdTaskId)).willReturn(List.of());
        given(checklistItemRepository.findChecklistByTaskId(createdTaskId)).willReturn(List.of());
        given(taskDependencyRepository.findDependenciesOfTask(createdTaskId)).willReturn(List.of());
        given(boardClient.findById(boardId))
            .willReturn(Optional.of(new BoardSummaryDto(boardId, "NB", "Nusa Bioscience", BoardStatus.ACTIVE)));
        given(boardClient.getColumnCategories(Set.of(boardId))).willReturn(Map.of(columnId, TaskCategory.NOT_STARTED));
        given(taskAssigneeRepository.findAssigneeUserIds(createdTaskId)).willReturn(List.of(userId));
        given(userClient.findSummariesByIds(Set.of(userId)))
            .willReturn(List.of(new UserSummaryDto(userId, "Budi", "budi@proms.co.id", null)));

        TaskDetailResponse detail = taskService.createTask(currentUser, req);

        assertThat(detail.id()).isEqualTo(createdTaskId);
        assertThat(detail.key()).isEqualTo("NB-23");
        verify(taskAssigneeRepository).saveAll(anyCollection());
        verify(checklistItemRepository).saveAll(anyCollection());
        verify(taskActivityRepository).save(any());
    }

    @Test
    @DisplayName("GIVEN non-member assignee WHEN createTask THEN throws VALIDATION BusinessException")
    void givenNonMemberAssignee_whenCreateTask_thenThrowsValidation() {
        UUID boardId = UUID.randomUUID();
        UUID workstreamId = UUID.randomUUID();
        UUID columnId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();

        CreateTaskRequest req = new CreateTaskRequest(
            boardId, "Task", workstreamId, columnId, List.of(outsiderId),
            null, TaskPriority.MEDIUM, null, null, null, null);

        BoardPermissionDto permission = new BoardPermissionDto(
            boardId, userId, BoardMemberRole.MEMBER, false, BoardStatus.ACTIVE);
        BoardTaskCreationContextDto ctx = new BoardTaskCreationContextDto(
            boardId, "NB", "Nusa Bioscience", columnId, TaskCategory.NOT_STARTED, permission);

        given(boardClient.resolveTaskCreationContext(boardId, userId, workstreamId, columnId)).willReturn(ctx);
        given(boardClient.findMemberUserIds(boardId)).willReturn(Set.of(userId));

        assertThatThrownBy(() -> taskService.createTask(currentUser, req))
            .isInstanceOf(BusinessException.class)
            .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.VALIDATION));
    }
}
```

- [ ] **Step 2: Run test to verify failure**

Run: `rtk ./mvnw test -Dtest="TaskServiceTest"`
Expected: FAIL (methods `getBoardTasks` & `createTask` do not exist).

- [ ] **Step 3: Implement `getBoardTasks` and `createTask` in `TaskService.java`**

Add methods to `TaskService.java`:
```java
    private static final String FILTER_WORKSTREAM_ID = "workstreamId";
    private static final String FILTER_ASSIGNEE_ID = "assigneeId";
    private static final String FILTER_PRIORITY = "priority";
    private static final String FILTER_OVERDUE = "overdue";
    private static final String FILTER_QUERY = "q";

    /** API-14 {@code GET /tasks}: daftar task di board urut kolom lalu posisi. */
    public TaskCursorResponse<TaskListItemResponse> getBoardTasks(CurrentUser currentUser, BoardTasksFilter filter) {
        UUID userId = currentUser.userId();
        BoardPermissionDto permission = boardClient.getPermission(filter.boardId(), userId)
            .orElseThrow(() -> new ResourceNotFoundException(
                CommonErrorCode.BOARD_NOT_FOUND,
                Messages.get("task.error.board_not_found")));

        BoardTasksFilter effectiveFilter = mergeSavedViewFilters(filter, userId);
        Map<UUID, String> columnCategories = boardClient.getColumnCategories(List.of(filter.boardId()));
        LocalDate today = tenantToday(currentUser.activeTenantId());

        Specification<Task> spec = boardTasksSpec(effectiveFilter, permission, today);
        int limit = resolveLimit(
            effectiveFilter.limit(),
            TaskLimits.BOARD_TASKS_DEFAULT_PAGE_SIZE,
            TaskLimits.BOARD_TASKS_MAX_PAGE_SIZE);
        int offset = decodeCursorNumber(effectiveFilter.cursor(), CURSOR_OFFSET).map(Long::intValue).orElse(0);
        PageRequest pageable = PageRequest.of(
            offset / limit,
            limit,
            Sort.by(Sort.Order.asc("columnId"), Sort.Order.asc("position"), Sort.Order.asc("id")));
        Page<Task> page = taskRepository.findAll(spec, pageable);

        List<TaskListItemResponse> items = toListItems(page.getContent(), columnCategories, today);
        String nextCursor = page.hasNext()
            ? encodeCursor(CURSOR_OFFSET_TEMPLATE, (long) offset + items.size())
            : null;
        return new TaskCursorResponse<>(items, nextCursor);
    }

    /** API-19 {@code POST /tasks}: membuat task baru beserta assignee, checklist, subtask, dan activity. */
    @Transactional
    public TaskDetailResponse createTask(CurrentUser currentUser, CreateTaskRequest request) {
        UUID userId = currentUser.userId();
        UUID tenantId = currentUser.activeTenantId();
        BoardTaskCreationContextDto ctx = boardClient.resolveTaskCreationContext(
            request.boardId(), userId, request.workstreamId(), request.columnId());

        Set<UUID> assigneeIds = new LinkedHashSet<>();
        if (request.assigneeIds() != null) {
            request.assigneeIds().stream().filter(Objects::nonNull).forEach(assigneeIds::add);
        }
        if (!assigneeIds.isEmpty()) {
            Set<UUID> boardMembers = boardClient.findMemberUserIds(ctx.boardId());
            if (!boardMembers.containsAll(assigneeIds)) {
                throw new BusinessException(CommonErrorCode.VALIDATION,
                    Messages.get("task.error.assignee_not_member"));
            }
        }

        String nextPosition = taskRepository.findLastPositionInColumn(ctx.columnId())
            .map(FractionalIndex::keyAfter)
            .orElse(TaskLimits.DEFAULT_POSITION);

        Task task = taskMapper.toEntity(request);
        task.setTenantId(tenantId);
        task.setBoardId(ctx.boardId());
        task.setWorkstreamId(request.workstreamId());
        task.setColumnId(ctx.columnId());
        task.setPosition(nextPosition);
        task.setTitle(request.title().trim());
        task.setPriority(request.priority() != null ? request.priority() : TaskPriority.MEDIUM);
        task.setCreatedBy(userId);

        task = taskRepository.saveAndFlush(task);
        entityManager.refresh(task);

        final Task savedTask = task;
        if (!assigneeIds.isEmpty()) {
            taskAssigneeRepository.saveAll(Lookups.map(assigneeIds, assigneeId -> newAssignee(savedTask, assigneeId)));
        }

        if (request.checklists() != null && !request.checklists().isEmpty()) {
            List<ChecklistItem> checklistItems = new ArrayList<>(request.checklists().size());
            for (int i = 0; i < request.checklists().size(); i++) {
                ChecklistItem item = taskMapper.toChecklistEntity(request.checklists().get(i));
                item.setTenantId(tenantId);
                item.setTaskId(savedTask.getId());
                item.setTitle(item.getTitle().trim());
                item.setPosition(i);
                checklistItems.add(item);
            }
            checklistItemRepository.saveAll(checklistItems);
        }

        if (request.subtasks() != null && !request.subtasks().isEmpty()) {
            List<Task> subtasks = new ArrayList<>(request.subtasks().size());
            String subPos = TaskLimits.DEFAULT_POSITION;
            for (CreateTaskRequest.SubtaskInput input : request.subtasks()) {
                Task subtask = taskMapper.toSubtaskEntity(input);
                subtask.setTenantId(tenantId);
                subtask.setBoardId(ctx.boardId());
                subtask.setParentId(savedTask.getId());
                subtask.setWorkstreamId(request.workstreamId());
                subtask.setColumnId(ctx.columnId());
                subtask.setPosition(subPos);
                subtask.setTitle(input.title().trim());
                subtask.setPriority(TaskPriority.MEDIUM);
                subtask.setCreatedBy(userId);
                subtasks.add(subtask);
                subPos = FractionalIndex.keyAfter(subPos);
            }
            taskRepository.saveAll(subtasks);
        }

        TaskActivities createdActivity = new TaskActivities();
        createdActivity.setTenantId(tenantId);
        createdActivity.setTaskId(savedTask.getId());
        createdActivity.setActorId(userId);
        createdActivity.setAction(TaskActivityAction.CREATED);
        taskActivityRepository.save(createdActivity);

        return buildDetail(savedTask, ctx.permission());
    }
```

And add helper methods (`mergeSavedViewFilters`, `boardTasksSpec`, `resolveLimit`, and safe JSON parsers) in `TaskService.java`:
```java
    private BoardTasksFilter mergeSavedViewFilters(BoardTasksFilter filter, UUID userId) {
        if (filter.viewId() == null) {
            return filter;
        }
        Map<String, Object> saved = boardClient.findSavedViewFilters(filter.boardId(), filter.viewId(), userId)
            .orElse(Map.of());
        if (saved.isEmpty()) {
            return filter;
        }
        UUID workstreamId = filter.workstreamId() != null
            ? filter.workstreamId()
            : parseUuid(saved.get(FILTER_WORKSTREAM_ID));
        UUID assigneeId = filter.assigneeId() != null
            ? filter.assigneeId()
            : parseUuid(saved.get(FILTER_ASSIGNEE_ID));
        String priority = filter.priority() != null
            ? filter.priority()
            : parsePriority(saved.get(FILTER_PRIORITY));
        Boolean overdue = filter.overdue() != null
            ? filter.overdue()
            : parseBoolean(saved.get(FILTER_OVERDUE));
        String q = filter.q() != null
            ? filter.q()
            : parseString(saved.get(FILTER_QUERY));
        return new BoardTasksFilter(
            filter.boardId(), q, workstreamId, assigneeId, priority, overdue, filter.viewId(), filter.limit(),
            filter.cursor());
    }

    private static Specification<Task> boardTasksSpec(
        BoardTasksFilter filter,
        BoardPermissionDto permission,
        LocalDate today) {
        Specification<Task> spec = TaskSpec.isActive()
            .and(TaskSpec.inBoard(filter.boardId()))
            .and(TaskSpec.topLevel());

        if (filter.workstreamId() != null) {
            spec = spec.and(TaskSpec.inWorkstream(filter.workstreamId()));
        }
        if (filter.assigneeId() != null) {
            spec = spec.and(TaskSpec.assignedTo(filter.assigneeId()));
        }
        if (filter.priority() != null) {
            spec = spec.and(TaskSpec.hasPriority(filter.priority()));
        }
        if (Boolean.TRUE.equals(filter.overdue())) {
            spec = spec.and(TaskSpec.dueBefore(today));
        }
        if (filter.q() != null && !filter.q().isBlank()) {
            spec = spec.and(TaskSpec.keywordMatches(filter.q()));
        }
        if (BoardMemberRole.GUEST.equalsIgnoreCase(permission.role())) {
            spec = spec.and(TaskSpec.sharedWithClient());
        }
        return spec;
    }

    private static int resolveLimit(Integer limit, int defaultSize, int maxSize) {
        if (limit == null || limit < 1) {
            return defaultSize;
        }
        return Math.min(limit, maxSize);
    }

    private static UUID parseUuid(Object raw) {
        if (raw == null) {
            return null;
        }
        try {
            return UUID.fromString(raw.toString().trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String parsePriority(Object raw) {
        if (raw == null) {
            return null;
        }
        String val = raw.toString().trim();
        return TaskPriority.ALL.contains(val) ? val : null;
    }

    private static Boolean parseBoolean(Object raw) {
        if (raw instanceof Boolean bool) {
            return bool;
        }
        if (raw instanceof String str && ("true".equalsIgnoreCase(str) || "false".equalsIgnoreCase(str))) {
            return Boolean.parseBoolean(str);
        }
        return null;
    }

    private static String parseString(Object raw) {
        if (raw == null) {
            return null;
        }
        String val = raw.toString().trim();
        return val.isEmpty() ? null : val;
    }
```

- [ ] **Step 4: Run test to verify pass**

Run: `rtk ./mvnw test -Dtest="TaskServiceTest"`
Expected: PASS.

---

### Task 6: `TaskApi` & `TaskController` — Path `API-04`/`API-73` & Endpoint `API-14`/`API-19`

**Files:**
- Modify: `src/main/java/com/hyperdata/proms/module/work/task/controller/TaskApi.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/task/controller/TaskController.java`
- Create: `src/test/java/com/hyperdata/proms/module/work/task/controller/TaskControllerTest.java`

**Interfaces:**
- Consumes: `TaskService#getBoardTasks`, `TaskService#createTask`, `TaskService#getMyTasks`, `TaskService#getMyTaskSummary`
- Produces:
  - `GET /api/v1/me/tasks` (`API-04`)
  - `GET /api/v1/me/tasks/summary` (`API-73`)
  - `GET /api/v1/tasks` (`API-14`)
  - `POST /api/v1/tasks` (`API-19`)

- [ ] **Step 1: Write failing controller tests in `TaskControllerTest.java` (`standaloneSetup`)**

```java
package com.hyperdata.proms.module.work.task.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.hyperdata.proms.common.exception.GlobalExceptionHandler;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.work.task.constant.TaskCategory;
import com.hyperdata.proms.module.work.task.constant.TaskDueDate;
import com.hyperdata.proms.module.work.task.constant.TaskPriority;
import com.hyperdata.proms.module.work.task.dto.CreateTaskRequest;
import com.hyperdata.proms.module.work.task.dto.MyTaskSummaryResponse;
import com.hyperdata.proms.module.work.task.dto.TaskCursorResponse;
import com.hyperdata.proms.module.work.task.dto.TaskDetailResponse;
import com.hyperdata.proms.module.work.task.dto.TaskListItemResponse;
import com.hyperdata.proms.module.work.task.service.TaskService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class TaskControllerTest {

    @Mock
    private TaskService taskService;

    @InjectMocks
    private TaskController taskController;

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;
    private CurrentUser currentUser;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(taskController)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        currentUser = new CurrentUser(UUID.randomUUID(), "user@proms.co.id", UUID.randomUUID(), "member", 1L);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(currentUser, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GIVEN authenticated user WHEN GET /api/v1/me/tasks THEN returns 200")
    void givenAuthenticatedUser_whenGetMyTasks_thenReturns200() throws Exception {
        given(taskService.getMyTasks(eq(currentUser), any()))
            .willReturn(new TaskCursorResponse<>(List.of(), null));

        mockMvc.perform(get("/api/v1/me/tasks"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200))
            .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    @DisplayName("GIVEN authenticated user WHEN GET /api/v1/me/tasks/summary THEN returns 200")
    void givenAuthenticatedUser_whenGetMyTaskSummary_thenReturns200() throws Exception {
        given(taskService.getMyTaskSummary(currentUser)).willReturn(new MyTaskSummaryResponse(1, 0, 2, 5));

        mockMvc.perform(get("/api/v1/me/tasks/summary"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.today").value(1))
            .andExpect(jsonPath("$.data.all").value(5));
    }

    @Test
    @DisplayName("GIVEN boardId param WHEN GET /api/v1/tasks THEN returns 200 with tasks")
    void givenBoardId_whenGetBoardTasks_thenReturns200() throws Exception {
        UUID boardId = UUID.randomUUID();
        TaskListItemResponse item = new TaskListItemResponse(
            UUID.randomUUID(), "NB-12", boardId, "Nusa Bioscience", UUID.randomUUID(),
            TaskCategory.IN_PROGRESS, "Sensor", TaskPriority.HIGH, LocalDate.now(),
            TaskDueDate.SOON, 0, List.of(), false, 0, 0, 0, Instant.now());

        given(taskService.getBoardTasks(eq(currentUser), any()))
            .willReturn(new TaskCursorResponse<>(List.of(item), null));

        mockMvc.perform(get("/api/v1/tasks").param("boardId", boardId.toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200))
            .andExpect(jsonPath("$.data[0].key").value("NB-12"));
    }

    @Test
    @DisplayName("GIVEN missing boardId WHEN GET /api/v1/tasks THEN returns 422 VALIDATION")
    void givenMissingBoardId_whenGetBoardTasks_thenReturns422() throws Exception {
        mockMvc.perform(get("/api/v1/tasks"))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.error.code").value("VALIDATION"));
    }

    @Test
    @DisplayName("GIVEN valid payload WHEN POST /api/v1/tasks THEN returns 201 Created")
    void givenValidPayload_whenCreateTask_thenReturns201() throws Exception {
        UUID boardId = UUID.randomUUID();
        UUID wsId = UUID.randomUUID();
        CreateTaskRequest req = new CreateTaskRequest(
            boardId, "Ganti kabel sensor", wsId, null, null, null, TaskPriority.MEDIUM, null, null, null, null);
        TaskDetailResponse detail = new TaskDetailResponse(
            UUID.randomUUID(), "NB-23", boardId, "Nusa Bioscience", wsId, UUID.randomUUID(),
            TaskCategory.NOT_STARTED, null, "Ganti kabel sensor", null, TaskPriority.MEDIUM,
            null, null, TaskDueDate.NONE, 0, null, false, null, null, false,
            List.of(), List.of(), List.of(), new TaskDetailResponse.DependenciesResponse(List.of(), List.of()),
            List.of(), new TaskDetailResponse.TaskPermissionResponse(true, true, true), null, Instant.now(),
            Instant.now());

        given(taskService.createTask(eq(currentUser), any())).willReturn(detail);

        mockMvc.perform(post("/api/v1/tasks")
            .header("Idempotency-Key", "7f3c2a1e-mob-0001")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.statusCode").value(201))
            .andExpect(jsonPath("$.data.key").value("NB-23"));
    }
}
```

- [ ] **Step 2: Run test to verify failure**

Run: `rtk ./mvnw test -Dtest="TaskControllerTest"`
Expected: FAIL (404 on `/api/v1/me/tasks`, `/api/v1/tasks`).

- [ ] **Step 3: Update `TaskApi.java` & `TaskController.java`**

In `TaskApi.java`:
- Change `@GetMapping("/tasks/me")` → `@GetMapping("/me/tasks")`
- Change `@GetMapping("/tasks/me/summary")` → `@GetMapping("/me/tasks/summary")`
- Add `@GetMapping("/tasks")` (`getBoardTasks`) and `@PostMapping("/tasks")` + `@ResponseStatus(HttpStatus.CREATED)` (`createTask`):
```java
    @Operation(
        summary = "Daftar Task pada Board",
        description = "API-14. Daftar task induk pada board, urut kolom lalu posisi. Mendukung filter workstream, "
            + "assignee, priority, overdue, pencarian teks, saved view (viewId), dan cursor.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Daftar task board berhasil diambil"),
        @ApiResponse(
            responseCode = "404",
            description = "BOARD_NOT_FOUND: board tidak ditemukan atau user bukan anggota",
            content = @Content(schema = @Schema(implementation = RestResponse.class))),
        @ApiResponse(
            responseCode = "422",
            description = "VALIDATION: boardId kosong atau parameter filter tidak valid",
            content = @Content(schema = @Schema(implementation = RestResponse.class)))
    })
    @GetMapping("/tasks")
    RestResponse<List<TaskListItemResponse>> getBoardTasks(
        @ParameterObject
        @ModelAttribute
        BoardTasksFilter filter);

    @Operation(
        summary = "Buat Task Baru",
        description = "API-19. Membuat task baru pada board beserta assignee, checklist awal, dan subtask awal.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Task berhasil dibuat"),
        @ApiResponse(
            responseCode = "403",
            description = "FORBIDDEN_TASK_CREATE: viewer/guest tidak boleh membuat task",
            content = @Content(schema = @Schema(implementation = RestResponse.class))),
        @ApiResponse(
            responseCode = "404",
            description = "BOARD_NOT_FOUND / WORKSTREAM_NOT_FOUND / COLUMN_NOT_FOUND",
            content = @Content(schema = @Schema(implementation = RestResponse.class))),
        @ApiResponse(
            responseCode = "409",
            description = "BOARD_ARCHIVED: board sudah diarsipkan",
            content = @Content(schema = @Schema(implementation = RestResponse.class))),
        @ApiResponse(
            responseCode = "422",
            description = "VALIDATION: payload tidak valid atau assignee bukan anggota board",
            content = @Content(schema = @Schema(implementation = RestResponse.class)))
    })
    @PostMapping("/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    RestResponse<TaskDetailResponse> createTask(
        @Parameter(description = "Idempotency key opsional", required = false)
        @RequestHeader(value = "Idempotency-Key", required = false)
        String idempotencyKey,
        @RequestBody
        CreateTaskRequest request);
```

In `TaskController.java`:
```java
    @Override
    public RestResponse<List<TaskListItemResponse>> getBoardTasks(BoardTasksFilter filter) {
        BoardTasksFilter.validator.validate(filter).throwIfInvalid(ValidationException::new);
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        TaskCursorResponse<TaskListItemResponse> page = taskService.getBoardTasks(currentUser, filter);
        return RestResponse.ok(page.items(), page.meta(), Messages.get("task.board_tasks.retrieved"));
    }

    @Override
    public RestResponse<TaskDetailResponse> createTask(String idempotencyKey, CreateTaskRequest request) {
        CreateTaskRequest.validator.validate(request).throwIfInvalid(ValidationException::new);
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        TaskDetailResponse created = taskService.createTask(currentUser, request);
        return RestResponse.created(created, Messages.get("task.created.success", created.key()));
    }
```

- [ ] **Step 4: Run test to verify pass**

Run: `rtk ./mvnw test -Dtest="TaskControllerTest"`
Expected: PASS.

---

### Task 7: `WorkflowTemplateController` (`API-50`) & Pembersihan Rute Lama / Dead Code

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/work/board/controller/WorkflowTemplateApi.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/board/controller/WorkflowTemplateController.java`
- Create: `src/test/java/com/hyperdata/proms/module/work/board/controller/WorkflowTemplateControllerTest.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/board/controller/BoardApi.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/board/controller/BoardController.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/board/service/BoardService.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/client/contract/TaskClient.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/client/impl/TaskClientImpl.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/task/mapper/TaskMapper.java`
- Delete: `src/main/java/com/hyperdata/proms/module/work/board/dto/CreateBoardTaskRequest.java`
- Delete: `src/test/java/com/hyperdata/proms/module/work/board/CreateBoardTaskRequestValidationTest.java`
- Delete: `src/main/java/com/hyperdata/proms/module/work/client/dto/BoardTaskFilterDto.java`
- Delete: `src/main/java/com/hyperdata/proms/module/work/client/dto/CreateTaskCommand.java`
- Delete: `src/main/java/com/hyperdata/proms/module/work/client/dto/TaskCreatedDto.java`
- Delete: `src/main/java/com/hyperdata/proms/module/communication/client/contract/ChatClient.java`
- Delete: `src/main/java/com/hyperdata/proms/module/communication/client/impl/ChatClientImpl.java`
- Delete: `src/main/java/com/hyperdata/proms/module/communication/client/dto/ChatChannelSummaryDto.java`
- Delete: `src/test/java/com/hyperdata/proms/module/communication/client/ChatClientImplTest.java`
- Modify: `src/test/java/com/hyperdata/proms/module/work/board/controller/BoardControllerTest.java`
- Modify: `src/test/java/com/hyperdata/proms/module/work/board/BoardServiceTest.java`
- Modify: `src/test/java/com/hyperdata/proms/module/work/client/TaskClientImplTest.java`

- [ ] **Step 1: Create `WorkflowTemplateApi.java`, `WorkflowTemplateController.java`, and failing `WorkflowTemplateControllerTest.java`**

`WorkflowTemplateApi.java`:
```java
package com.hyperdata.proms.module.work.board.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.module.work.board.dto.WorkflowTemplateResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Tag(name = "Boards", description = "Manajemen data project boards, kanban columns, dan board tasks")
@RequestMapping("/api/v1")
public interface WorkflowTemplateApi {

    @Operation(
        summary = "Daftar Template Alur Kerja",
        description = "API-50. Mengambil daftar preset template alur kerja beserta susunan kolom kanban.")
    @GetMapping("/workflow-templates")
    RestResponse<List<WorkflowTemplateResponse>> getWorkflowTemplates();
}
```

`WorkflowTemplateController.java`:
```java
package com.hyperdata.proms.module.work.board.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.SecurityContextHelper;
import com.hyperdata.proms.module.work.board.dto.WorkflowTemplateResponse;
import com.hyperdata.proms.module.work.board.service.BoardService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class WorkflowTemplateController implements WorkflowTemplateApi {

    private final BoardService boardService;

    @Override
    public RestResponse<List<WorkflowTemplateResponse>> getWorkflowTemplates() {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.ok(
            boardService.getWorkflowTemplates(currentUser),
            "Template workflow berhasil diambil");
    }
}
```

`WorkflowTemplateControllerTest.java`:
```java
package com.hyperdata.proms.module.work.board.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyperdata.proms.common.exception.GlobalExceptionHandler;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.work.board.dto.WorkflowTemplateResponse;
import com.hyperdata.proms.module.work.board.service.BoardService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class WorkflowTemplateControllerTest {

    @Mock
    private BoardService boardService;

    @InjectMocks
    private WorkflowTemplateController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
        CurrentUser currentUser = new CurrentUser(UUID.randomUUID(), "user@proms.co.id", UUID.randomUUID(), "member", 1L);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(currentUser, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GIVEN authenticated user WHEN GET /api/v1/workflow-templates THEN returns 200 OK")
    void givenAuthenticatedUser_whenGetWorkflowTemplates_thenReturns200() throws Exception {
        var template = new WorkflowTemplateResponse(
            UUID.randomUUID(),
            "Default Workflow",
            "Standar 4 kolom",
            true,
            List.of(new WorkflowTemplateResponse.WorkflowTemplateColumnDto("Backlog", "not_started", "#1E293B")));
        given(boardService.getWorkflowTemplates(any())).willReturn(List.of(template));

        mockMvc.perform(get("/api/v1/workflow-templates"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200))
            .andExpect(jsonPath("$.data[0].name").value("Default Workflow"));
    }
}
```

- [ ] **Step 2: Remove old routes & dead code across `BoardApi`, `BoardController`, `BoardService`, `TaskClient`, `TaskClientImpl`, `TaskMapper`, and obsolete DTOs/clients**

1. Remove `getBoardTasks`, `createBoardTask`, `getBoardChatChannels`, `getWorkflowTemplates` from `BoardApi` & `BoardController`.
2. Remove `getBoardTasks`, `createBoardTask`, `getBoardChatChannels`, and field `ChatClient` from `BoardService` (and unused imports).
3. Remove `getTasksByBoard` & `createTask` from `TaskClient` & `TaskClientImpl` (and unused imports).
4. Remove `toEntity(CreateTaskCommand)` and `toCreatedDto(Task, String)` from `TaskMapper`.
5. Delete unused files: `CreateBoardTaskRequest.java`, `CreateBoardTaskRequestValidationTest.java`, `BoardTaskFilterDto.java`, `CreateTaskCommand.java`, `TaskCreatedDto.java`, `ChatClient.java`, `ChatClientImpl.java`, `ChatChannelSummaryDto.java`, `ChatClientImplTest.java` (first verify with `rtk grep` that `ChatChannelSummaryDto` has zero remaining callers).
6. Remove corresponding obsolete tests from `BoardControllerTest`, `BoardServiceTest` (including `@Mock ChatClient`), and `TaskClientImplTest`.

- [ ] **Step 3: Run tests to verify pass**

Run: `rtk ./mvnw test -Dtest="WorkflowTemplateControllerTest,BoardControllerTest,BoardServiceTest,TaskClientImplTest"`
Expected: PASS.

---

### Task 8: Final Formatting, Architecture Guardrails, OpenAPI & Full Verification

- [ ] **Step 1: Format code with Spotless**

Run: `rtk ./mvnw spotless:apply`
Expected: PASS.

- [ ] **Step 2: Run targeted module tests + ArchitectureTest + OpenApiConfigTest**

Run: `rtk ./mvnw test -Dtest="com.hyperdata.proms.module.work.**.*Test,com.hyperdata.proms.module.chat.**.*Test,ArchitectureTest,OpenApiConfigTest"`
Expected: PASS (0 failures, 0 errors).

- [ ] **Step 3: Run full verification gate**

Run: `rtk ./mvnw clean verify`
Expected: BUILD SUCCESS (Spotless, ArchUnit, JUnit, JaCoCo).

- [ ] **Step 4: Check `git status` and `git diff --stat`**

Run: `rtk git status`
Expected: Clean working tree containing only intended changes; do not auto-commit.
