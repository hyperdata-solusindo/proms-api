# Design Spec: Penyelarasan Path Kontrak API v1.1 (`Board`, `Task`, `Chat Channel`) & Wiring `TaskClient`

**Date**: 2026-12-15
**Status**: Approved Design (Pending Spec Review)
**Sub-project**: 1 of 3 (`path-alignment + TaskClient wiring`, sebelum `work.comment` dan `work.attachment`)
**Sources**:
- Google Drive: `Kontrak-API-Mobile-PROMS-v1.1-per-layar.docx` (v1.1, 2026-11-23)
- Repository mapping: [`docs/mobile-v1-api-mapping-spring.md`](../../mobile-v1-api-mapping-spring.md)
- Master directives: [`AGENTS.md`](../../../AGENTS.md) & [`docs/rules/`](../../rules/)
- Database baseline: [`04-proms-tables.sql`](../../../src/main/resources/db/changelog/changes/04-proms-tables.sql) & [`02-functions.sql`](../../../src/main/resources/db/changelog/changes/02-functions.sql)

---

## 1. Overview & Locked Decisions

Sub-proyek ini menyelaraskan path endpoint modul `work.board`, `work.task`, dan `chat.channel` agar 100% sesuai **Kontrak API Mobile PROMS v1.1**, sekaligus menghilangkan implementasi stub pada `TaskClientImpl` dan `ChatClientImpl`.

### Scope Endpoint

| API ID | Method & Path (Kontrak v1.1) | Modul Pemilik | Perubahan Utama |
|---|---|---|---|
| `API-50` | `GET /api/v1/workflow-templates` | `work.board` | Dipindah dari `/api/v1/boards/workflow-templates` ke `WorkflowTemplateApi` / `WorkflowTemplateController` |
| `API-44` | `GET /api/v1/chat/channels?boardId=` | `chat.channel` | Menambah query param opsional `boardId` pada `ChatChannelApi#listChannels`; rute lama `/boards/{boardId}/chat/channels` dihapus |
| `API-14` | `GET /api/v1/tasks?boardId=...` | `work.task` | Dipindah dari `/api/v1/boards/{boardId}/tasks` langsung ke `TaskApi` / `TaskService` dengan implementasi nyata |
| `API-19` | `POST /api/v1/tasks` | `work.task` | Dipindah dari `/api/v1/boards/{boardId}/tasks` langsung ke `TaskApi` / `TaskService` dengan `boardId` di request body & persistensi nyata |
| `API-04` | `GET /api/v1/me/tasks` | `work.task` | Path diubah dari `/api/v1/tasks/me` ke `/api/v1/me/tasks` |
| `API-73` | `GET /api/v1/me/tasks/summary` | `work.task` | Path diubah dari `/api/v1/tasks/me/summary` ke `/api/v1/me/tasks/summary` |

### Locked Design Decisions
1. **Replace Path Total (Tanpa Alias Backward-Compat)**: Seluruh rute lama (`/boards/workflow-templates`, `/boards/{boardId}/chat/channels`, `/boards/{boardId}/tasks`, `/tasks/me`, `/tasks/me/summary`) dihapus dari controller terkait; unit test dan OpenAPI docs diperbarui ke path kontrak v1.1.
2. **Resource-Owned Service Direct + Slim `TaskClient`**: `API-14` dan `API-19` langsung ditangani `TaskController` → `TaskService` (tidak lagi lewat `BoardService` → `TaskClient`). Method `getTasksByBoard` dan `createTask` dihapus dari `TaskClient` beserta DTO mati (`BoardTaskFilterDto`, `CreateTaskCommand`, `TaskCreatedDto`, `CreateBoardTaskRequest`) dan `ChatClient`/`ChatClientImpl` jika tidak memiliki konsumen lain.
3. **Tanpa Perubahan Skema DB (`workflow_templates`)**: `API-50` menggunakan skema `proms.workflow_templates` dan `proms.template_columns` yang sudah ada tanpa menambah kolom baru.
4. **Sub-proyek Terpisah**: `work.comment` (`API-20`, `API-21`) dan `work.attachment` (`API-24`, `API-25`, `API-26`, `API-69`) dikerjakan di sub-proyek berikutnya; `API-63` (`checklist-templates`) ditunda karena masih berstatus *Usulan*.

---

## 2. Architecture & Cross-Module Contracts

### 2.1 Package & File Impact

```text
com.hyperdata.proms.module/
├── chat/channel/
│   ├── controller/
│   │   ├── ChatChannelApi.java               # Tambah @RequestParam(required = false) UUID boardId pada listChannels
│   │   └── ChatChannelController.java        # Delegasi boardId != null ke listChannelsByBoard
│   ├── repository/
│   │   └── ChatChannelRepository.java        # Tambah Level 2 @Query findVisibleBoardChannelsForUser
│   └── service/
│       └── ChatChannelService.java           # Injeksi BoardClient; tambah listChannelsByBoard
├── communication/client/                     # Hapus ChatClient, ChatClientImpl, ChatClientImplTest (bila tidak ada pemanggil lain)
└── work/
    ├── board/
    │   ├── controller/
    │   │   ├── BoardApi.java                 # Hapus getBoardTasks, createBoardTask, getBoardChatChannels, getWorkflowTemplates
    │   │   ├── BoardController.java          # Hapus 4 handler di atas
    │   │   ├── WorkflowTemplateApi.java      # [BARU] @RequestMapping("/api/v1"), @Tag(name = "Boards"), @GetMapping("/workflow-templates")
    │   │   └── WorkflowTemplateController.java # [BARU] @RestController delegasi ke BoardService.getWorkflowTemplates
    │   ├── dto/
    │   │   └── CreateBoardTaskRequest.java   # Hapus (dead code)
    │   └── service/
    │       └── BoardService.java             # Hapus getBoardTasks, createBoardTask, getBoardChatChannels, dan field ChatClient
    ├── client/
    │   ├── contract/
    │   │   ├── BoardClient.java              # Tambah resolveTaskCreationContext, findSavedViewFilters, findMemberUserIds
    │   │   └── TaskClient.java               # Hapus getTasksByBoard & createTask; pertahankan metrics, column counts, unassign, findRefsByIds
    │   ├── dto/
    │   │   ├── BoardTaskCreationContextDto.java # [BARU] record(boardId, boardKey, boardName, columnId, columnCategory, permission)
    │   │   ├── BoardTaskFilterDto.java       # Hapus (dead code)
    │   │   ├── CreateTaskCommand.java        # Hapus (dead code)
    │   │   └── TaskCreatedDto.java           # Hapus (dead code)
    │   └── impl/
    │       ├── BoardClientImpl.java          # Implementasi 3 method baru + pastikan hasAccess cek board aktif
    │       └── TaskClientImpl.java           # Implementasi nyata getBoardTaskMetrics, getColumnTaskCounts, unassignUserFromBoardTasks
    └── task/
        ├── constant/
        │   ├── TaskErrorCode.java            # Tambah FORBIDDEN_TASK_CREATE, WORKSTREAM_NOT_FOUND
        │   └── TaskLimits.java               # Tambah BOARD_TASKS_DEFAULT_PAGE_SIZE = 20, BOARD_TASKS_MAX_PAGE_SIZE = 100
        ├── controller/
        │   ├── TaskApi.java                  # Update path API-04/73; tambah API-14 (GET /tasks) & API-19 (POST /tasks)
        │   └── TaskController.java           # Handler getBoardTasks & createTask
        ├── dto/
        │   ├── BoardTasksFilter.java         # [BARU] record + YAVI validator untuk API-14
        │   └── CreateTaskRequest.java        # Tambah boardId (wajib); selaraskan ChecklistItemInput(title, isDone)
        ├── entity/
        │   ├── ChecklistItem.java            # Tambah @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
        │   └── Task.java                     # Tambah @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
        ├── mapper/
        │   └── TaskMapper.java               # Sesuaikan mapping ChecklistItemInput.title/isDone; hapus toEntity(CreateTaskCommand) & toCreatedDto
        └── service/
            └── TaskService.java              # Implementasi getBoardTasks (API-14) & createTask (API-19)
```

### 2.2 Cross-Module Rules (`ArchitectureTest` Compliance)
- `chat.channel.service.ChatChannelService` (domain `chat`) memanggil `work.client.contract.BoardClient` (domain `work`) — hanya mengakses `client.contract` dan `client.dto`.
- `work.task.service.TaskService` memanggil `BoardClient`, `UserClient`, dan `TenantClient` melalui kontrak client masing-masing (tanpa injeksi repository/service milik `board`).
- `work.client.impl.TaskClientImpl` dan `BoardClientImpl` sama-sama berada di domain `work`, sehingga `TaskClientImpl` boleh menginjeksi `TaskRepository`, `TaskAssigneeRepository`, `BoardRepository`, dan `BoardColumnRepository` tanpa membentuk ketergantungan antar-domain atau circular bean dengan `BoardService`.

---

## 3. Detailed Client & API Specifications

### 3.1 `BoardClient` Additions
1. **`BoardTaskCreationContextDto resolveTaskCreationContext(UUID boardId, UUID userId, UUID workstreamId, UUID columnId)`**:
   - Query `boardRepository.findActiveById(boardId)`. Jika kosong → lempar `ResourceNotFoundException(CommonErrorCode.BOARD_NOT_FOUND, Messages.get("task.error.board_not_found"))` (HTTP 404).
   - Cek keanggotaan `boardMemberRepository.findByBoardIdAndUserId(boardId, userId)` atau `board.getOwnerId().equals(userId)`. Jika bukan member maupun owner → lempar `404 BOARD_NOT_FOUND` (IDOR defense, tidak membocorkan keberadaan board).
   - Jika `BoardStatus.ARCHIVED.equalsIgnoreCase(board.getStatus())` → lempar `BusinessException(CommonErrorCode.BOARD_ARCHIVED, Messages.get("board.error.archived"), HttpStatus.CONFLICT)` (HTTP 409).
   - Jika role adalah `BoardMemberRole.VIEWER` atau `BoardMemberRole.GUEST` (dan bukan owner) → lempar `BusinessException(TaskErrorCode.FORBIDDEN_TASK_CREATE, Messages.get("board.error.viewer_cannot_create"), HttpStatus.FORBIDDEN)` (HTTP 403).
   - Validasi `workstreamId`: `workstreamRepository.findActiveWorkstreamById(workstreamId, boardId)` → jika kosong lempar `ResourceNotFoundException(TaskErrorCode.WORKSTREAM_NOT_FOUND, Messages.get("task.error.workstream_not_found"))` (HTTP 404).
   - Resolve `columnId`:
     - Jika `columnId != null`: `boardColumnRepository.findActiveColumnById(columnId, boardId)` → jika kosong lempar `ResourceNotFoundException(TaskErrorCode.COLUMN_NOT_FOUND, Messages.get("task.error.column_not_found"))` (HTTP 404).
     - Jika `columnId == null`: ambil kolom pertama dari `boardColumnRepository.findActiveColumnsByBoardId(boardId)` (terurut `position ASC`); jika kosong lempar `404 COLUMN_NOT_FOUND`.
   - Kembalikan `BoardTaskCreationContextDto`.
2. **`Optional<Map<String, Object>> findSavedViewFilters(UUID boardId, UUID viewId, UUID userId)`**:
   - Tambah Level 2 `@Query` `findActiveByIdAndBoardIdAndUserId` di `BoardSavedViewRepository` (`WHERE v.id = :viewId AND v.boardId = :boardId AND v.userId = :userId`). Jika tidak ditemukan → kembalikan `Optional.empty()`.
3. **`Set<UUID> findMemberUserIds(UUID boardId)`**:
   - Mengambil seluruh `userId` anggota board dari `boardMemberRepository.findByBoardId(boardId)` ditambah `board.getOwnerId()` (jika board aktif) untuk validasi batch `assigneeIds`.
4. **`hasAccess(UUID boardId, UUID userId)` hardening**:
   - Pastikan `boardRepository.findActiveById(boardId)` harus ada sebelum mengembalikan `true` agar board yang sudah di-soft-delete tidak dianggap accessible oleh `boardMemberRepository`.

### 3.2 `TaskClientImpl` Real Wiring (Menghilangkan Stub)
1. **`Map<UUID, TaskMetricsDto> getBoardTaskMetrics(Collection<UUID> boardIds)`**:
   - Jika `boardIds == null || boardIds.isEmpty()` → `Map.of()`.
   - Ambil hitungan per `(boardId, columnId)` lewat `taskRepository.countActiveTasksGroupedByBoardAndColumn(boardIds)`.
   - Ambil `columnId -> category` lewat `boardColumnRepository.findActiveColumnsByBoardIds(boardIds)` (diubah ke `Map<UUID, String>` via `Lookups.toMap`).
   - Agregasi per `boardId`:
     - `not_started`, `to_do`, `backlog`, `ready` → `todo`
     - `in_progress`, `review` → `doing`
     - `blocked` → `blocked`
     - `done` → `done`
     - `total = todo + doing + blocked + done`
     - `active = total - done`
     - `progressPct = total == 0 ? 0 : (int) Math.round(done * 100.0 / total)`
   - Board tanpa task mengembalikan `TaskMetricsDto.empty()` di map atau default saat `getOrDefault`.
2. **`Map<UUID, Long> getColumnTaskCounts(UUID boardId)`**:
   - Jika `boardId == null` → `Map.of()`.
   - Panggil `taskRepository.countActiveTasksGroupedByColumn(boardId)` → `Lookups.toMap(counts, TaskColumnCountDto::columnId, TaskColumnCountDto::count)`.
3. **`void unassignUserFromBoardTasks(UUID boardId, UUID userId)`**:
   - Anotasi `@Transactional` (meng-override `readOnly = true` di class level).
   - Panggil `taskAssigneeRepository.unassignUserFromBoardTasks(boardId, userId)`.

### 3.3 `API-14`: `GET /api/v1/tasks` (`TaskApi#getBoardTasks`)
- **Query Params** (`BoardTasksFilter` record + YAVI):
  - `boardId` (`UUID`, **wajib** — `@NotNull` → `422 VALIDATION`)
  - `q` (`String`, opsional)
  - `workstreamId` (`UUID`, opsional)
  - `assigneeId` (`UUID`, opsional)
  - `priority` (`String`, opsional — bila non-null harus anggota `TaskPriority.ALL`)
  - `overdue` (`Boolean`, opsional)
  - `viewId` (`UUID`, opsional)
  - `limit` (`Integer`, opsional — rentang `1..100`, default `20`)
  - `cursor` (`String`, opsional — Base64url JSON `{"o":<offset>}`)
- **Flow**:
  1. Validasi `BoardTasksFilter.validator`.
  2. Cek akses board via `boardClient.getPermission(filter.boardId(), currentUser.userId())`. Jika kosong → `404 BOARD_NOT_FOUND`.
  3. Jika `filter.viewId() != null`, baca `boardClient.findSavedViewFilters(filter.boardId(), filter.viewId(), currentUser.userId())` dan terapkan key yang dikenal (`workstreamId` sebagai UUID, `assigneeId` sebagai UUID, `priority` sebagai String valid, `overdue` sebagai Boolean, `q` sebagai String) sebagai fallback jika parameter query eksplisit bernilai `null` (nilai tidak valid di JSON view diabaikan aman).
  4. Susun `Specification<Task>`:
     - `TaskSpec.isActive().and(TaskSpec.inBoard(boardId)).and(TaskSpec.topLevel())`
     - Opsional: `inWorkstream`, `assignedTo`, `hasPriority`, `dueBefore(today)` (bila `overdue == true`), `keywordMatches(q)`.
     - Jika `BoardMemberRole.GUEST.equals(permission.role())` → wajib `.and(TaskSpec.sharedWithClient())`.
  5. Query `taskRepository.findAll(spec, PageRequest.of(offset / limit, limit, Sort.by(asc("columnId"), asc("position"), asc("id"))))`.
  6. Enrich via `toListItems(page.getContent(), columnCategories, today)` dan kembalikan `RestResponse.ok(items, nextCursorMeta, Messages.get("task.board_tasks.retrieved"))`.

### 3.4 `API-19`: `POST /api/v1/tasks` (`TaskApi#createTask`)
- **Headers**: `Authorization`, `X-Tenant`, optional `Idempotency-Key` (`String`).
- **Request Body** (`CreateTaskRequest` record + YAVI):
  - `boardId` (`UUID`, **wajib** — `notNull()`)
  - `title` (`String`, **wajib** — `notBlank()`, maks `TaskLimits.TITLE_MAX_LENGTH = 200`)
  - `workstreamId` (`UUID`, **wajib** — `notNull()`)
  - `columnId` (`UUID`, opsional)
  - `assigneeIds` (`List<UUID>`, opsional)
  - `dueDate` (`LocalDate`, opsional)
  - `priority` (`String`, opsional — default `TaskPriority.MEDIUM`, bila diisi harus dalam `TaskPriority.ALL`)
  - `milestoneId` (`UUID`, opsional)
  - `description` (`Map<String, Object>`, opsional)
  - `checklists` (`List<ChecklistItemInput(String title, Boolean isDone)>`, opsional)
  - `subtasks` (`List<SubtaskInput(String title)>`, opsional)
- **Flow**:
  1. Validasi `CreateTaskRequest.validator`.
  2. Resolve context & permission via `boardClient.resolveTaskCreationContext(request.boardId(), userId, request.workstreamId(), request.columnId())`.
  3. Jika `assigneeIds` tidak kosong: ambil `Set<UUID> memberIds = boardClient.findMemberUserIds(request.boardId())`. Jika ada UUID yang bukan member (selain `null`), lempar `422 VALIDATION` dengan `Messages.get("task.error.assignee_not_member")`.
  4. Hitung posisi akhir pada kolom target: `taskRepository.findLastPositionInColumn(ctx.columnId())` → `FractionalIndex.keyAfter(lastPos)` (atau `TaskLimits.DEFAULT_POSITION` bila kolom kosong).
  5. Bangun `Task` via `taskMapper.toEntity(request)`, set `tenantId = currentUser.activeTenantId()`, `boardId = ctx.boardId()`, `workstreamId = request.workstreamId()`, `columnId = ctx.columnId()`, `position = nextPos`, `priority = request.priority() != null ? request.priority() : TaskPriority.MEDIUM`, `createdBy = userId` (`description` diserialisasi JSON via `TaskMapper.mapToJson`; `descriptionText` dibiarkan null sama seperti `updateTask`).
  6. `taskRepository.saveAndFlush(task)` lalu `entityManager.refresh(task)` agar `number` (dari trigger `proms.assign_task_number()`), `completedAt`, dan `updatedAt` terisi.
  7. Simpan `TaskAssignees` (deduplikasi), `ChecklistItem` (`position = 0, 1, ...`), subtask (`Task` dengan `parentId = task.getId()`, `boardId`, `workstreamId`, `columnId` sama, `position` berurutan, `priority = TaskPriority.MEDIUM`, `createdBy = userId`), dan `TaskActivities` (`action = TaskActivityAction.CREATED`, `actorId = userId`).
  8. Kembalikan `RestResponse.created(buildDetail(task, ctx.permission()), Messages.get("task.created.success", taskKey))` (HTTP 201).

### 3.5 `API-50`, `API-44`, `API-04`, `API-73`
- **`API-50` (`GET /api/v1/workflow-templates`)**:
  - `WorkflowTemplateApi` (`@Tag(name = "Boards", ...)`, `@RequestMapping("/api/v1")`, `@GetMapping("/workflow-templates")`) dan `WorkflowTemplateController` memanggil `boardService.getWorkflowTemplates(currentUser)`.
- **`API-44` (`GET /api/v1/chat/channels?boardId=`)**:
  - `ChatChannelApi#listChannels(@Parameter(...) @RequestParam(value = "boardId", required = false) UUID boardId)`.
  - Bila `boardId == null`: jalankan `chatChannelService.listChannels(tenantId, userId)`.
  - Bila `boardId != null`: jalankan `chatChannelService.listChannelsByBoard(tenantId, userId, boardId)`:
    - Cek `boardClient.hasAccess(boardId, userId)` → jika `false`, lempar `ResourceNotFoundException(CommonErrorCode.BOARD_NOT_FOUND, Messages.get("task.error.board_not_found"))` (`404 BOARD_NOT_FOUND`).
    - Panggil `channelRepository.findVisibleBoardChannelsForUser(tenantId, userId, boardId)` (Level 2 `@Query`: `c.tenantId = :tenantId AND c.scope = :scope AND c.boardId = :boardId AND c.deletedAt IS NULL AND c.isArchived = false` + join/exists `ChatChannelMember` aktif user yang `hiddenAt IS NULL`, `ORDER BY c.isDefault DESC, c.name ASC`) dan map dengan `mapper::toResponse`.
- **`API-04` & `API-73`**:
  - Di `TaskApi`: `@GetMapping("/me/tasks")` dan `@GetMapping("/me/tasks/summary")`.

---

## 4. Entities, Constants & Localization

- **Entities**:
  - [`Task.java`](../../../src/main/java/com/hyperdata/proms/module/work/task/entity/Task.java) & [`ChecklistItem.java`](../../../src/main/java/com/hyperdata/proms/module/work/task/entity/ChecklistItem.java): tambahkan `@UuidGenerator(style = UuidGenerator.Style.VERSION_7)` pada field `id` agar `save()` menghasilkan UUIDv7 secara otomatis sesuai Rule 5.
- **Constants & Zero Magic Strings**:
  - Gunakan [`TaskErrorCode`](../../../src/main/java/com/hyperdata/proms/module/work/task/constant/TaskErrorCode.java), [`CommonErrorCode`](../../../src/main/java/com/hyperdata/proms/common/exception/CommonErrorCode.java), [`TaskPriority`](../../../src/main/java/com/hyperdata/proms/module/work/task/constant/TaskPriority.java), [`TaskCategory`](../../../src/main/java/com/hyperdata/proms/module/work/task/constant/TaskCategory.java), [`ChatChannelScope`](../../../src/main/java/com/hyperdata/proms/module/chat/channel/constant/ChatChannelScope.java).
  - Tambahkan key i18n di [`task.properties`](../../../src/main/resources/messages/proms/task.properties) & [`task_en.properties`](../../../src/main/resources/messages/proms/task_en.properties):
    - `task.board_tasks.retrieved`, `task.created.success`, `task.error.workstream_not_found`, `task.error.forbidden_create`.

---

## 5. Testing & Verification Strategy

1. **Unit & Controller Tests (JUnit 5 + Mockito + MockMvc `standaloneSetup`, BDD `@DisplayName`)**:
   - `TaskControllerTest` *(baru)*: verifikasi path `/api/v1/me/tasks`, `/api/v1/me/tasks/summary`, `/api/v1/tasks` (`GET` & `POST`), validasi 422 saat `boardId` null, status 201 saat buat task, dan rute existing `API-15..22`.
   - `TaskServiceTest` *(baru)*: cakupan `getBoardTasks` (akses member, guest `sharedWithClient`, `viewId` filters, `overdue`, cursor), `createTask` (happy path dengan checklists/subtasks/assignees, non-member assignee 422, archived board 409, viewer forbidden 403), `getMyTasks`, `getMyTaskSummary`.
   - `TaskClientImplTest`: uji perhitungan nyata `getBoardTaskMetrics` (todo/doing/blocked/done/progressPct), `getColumnTaskCounts`, `unassignUserFromBoardTasks`, dan `findRefsByIds`.
   - `BoardClientImplTest`: uji `resolveTaskCreationContext` (default column resolution, workstream/column not found, archived, viewer forbidden, non-member 404), `findSavedViewFilters`, `findMemberUserIds`, `hasAccess` pada board aktif/terhapus.
   - `WorkflowTemplateControllerTest` *(baru)* / `BoardControllerTest` & `BoardServiceTest`: perbarui terhadap pemindahan 4 endpoint dan penghapusan `ChatClient`.
   - `ChatChannelControllerTest` & `ChatChannelServiceTest`: tambah skenario `GET /api/v1/chat/channels?boardId=` (member board 200, bukan member board 404 `BOARD_NOT_FOUND`).
2. **Quality Gates**:
   - `./mvnw test -Dtest="com.hyperdata.proms.module.work.**.*Test,com.hyperdata.proms.module.chat.**.*Test"`
   - `./mvnw test -Dtest="ArchitectureTest,OpenApiConfigTest"`
   - `./mvnw spotless:apply && ./mvnw spotless:check`
   - `./mvnw clean verify`
