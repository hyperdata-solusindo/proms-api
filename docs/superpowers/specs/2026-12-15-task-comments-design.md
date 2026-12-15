# Design Spec: Komentar Task (`work.comment` — `API-20`, `API-21`)

**Date**: 2026-12-15
**Status**: Approved Design (Pending Spec Review)
**Sub-project**: 2 of 3 (`work.comment`, setelah Sub-proyek 1 path alignment & sebelum Sub-proyek 3 `work.attachment`)
**Sources**:
- Google Drive: `Kontrak-API-Mobile-PROMS-v1.1-per-layar.docx` (v1.1, 2026-11-23)
- Repository mapping: [`docs/mobile-v1-api-mapping-spring.md`](../../mobile-v1-api-mapping-spring.md)
- Master directives: [`AGENTS.md`](../../../AGENTS.md) & [`docs/rules/`](../../rules/)
- Database baseline: [`04-proms-tables.sql`](../../../src/main/resources/db/changelog/changes/04-proms-tables.sql) (`proms.comments`, `proms.comment_mentions`, `proms.outbox_events`)

---

## 1. Overview & Locked Decisions

Mengimplementasikan modul komentar task pada paket `com.hyperdata.proms.module.work.comment` serta mengaktifkan hitungan `commentCount` nyata pada daftar task di `TaskService`:

| API ID | Method & Path | Modul | Deskripsi |
|---|---|---|---|
| `API-20` | `GET /api/v1/tasks/{taskId}/comments` | `work.comment` | Daftar komentar task berurut terbaru dulu dengan keyset cursor, filter visibilitas guest, dan daftar mention |
| `API-21` | `POST /api/v1/tasks/{taskId}/comments` | `work.comment` | Kirim komentar TipTap/ProseMirror JSON, ekstrak `bodyText` & `comment_mentions`, catat aktivitas `commented`, dan kirim outbox `CommentAdded` |

### Locked Design Decisions
1. **Otorisasi Role & Visibilitas (`API-21`)**:
   - `viewer` ditolak (`403 FORBIDDEN_TASK_COMMENT`).
   - `guest` hanya boleh mengomentari task dengan `sharedWithClient = true` (jika `false` → `404 TASK_NOT_FOUND`), dan hanya dengan `visibility = "client"` (jika `visibility == null` otomatis di-set `"client"`; jika mengirim `"internal"` → `403 FORBIDDEN_INTERNAL_COMMENT`).
   - Role tulis lainnya (`owner`, `admin`, `pm`, `member`, `lead`) bebas memilih `"internal"` (default jika `null`) atau `"client"`.
   - Board berstatus `archived` ditolak `409 BOARD_ARCHIVED`.
2. **Intra-Domain `work` + Outbox Lokal**:
   - `CommentService` berada dalam domain `work`, menggunakan `TaskRepository`, `TaskActivityRepository`, `BoardClient`, dan `UserClient`.
   - Event outbox `CommentAdded` ditulis via entitas `CommentOutboxEvent` lokal (`proms.outbox_events`) di `work.comment` untuk mencegah akses internal ke `collaboration.notification` maupun siklus `work ↔ collaboration`.
   - `TaskService#toListItems` memanggil batch query `CommentRepository.countActiveGroupedByTaskIds(taskIds)` untuk mengisi `commentCount` tanpa circular dependency.
3. **Tanpa Migrasi DDL Baru**: Tabel `proms.comments`, `proms.comment_mentions`, `proms.outbox_events`, indeks, FK, trigger `comments_touch`, dan RLS policy sudah tersedia.

---

## 2. Architecture & Package Layout

```text
com.hyperdata.proms.module.work/
├── client/dto/
│   └── TaskCommentCountDto.java          # [BARU] record(UUID taskId, long count)
├── comment/
│   ├── constant/
│   │   ├── CommentErrorCode.java         # FORBIDDEN_TASK_COMMENT, FORBIDDEN_INTERNAL_COMMENT
│   │   ├── CommentLimits.java            # DEFAULT_PAGE_SIZE=20, MAX_PAGE_SIZE=100, MAX_BODY_TEXT_LENGTH=10000
│   │   ├── CommentOutboxEventType.java   # COMMENT_ADDED = "CommentAdded"
│   │   └── CommentVisibility.java        # INTERNAL = "internal", CLIENT = "client", ALL = Set.of(...)
│   ├── controller/
│   │   ├── CommentApi.java               # @Tag(name = "Tasks"), @RequestMapping("/api/v1/tasks/{taskId}/comments")
│   │   └── CommentController.java        # @RestController implements CommentApi
│   ├── dto/
│   │   ├── CommentCursorResponse.java    # record(List<T> items, String nextCursor) + Meta(String nextCursor)
│   │   ├── CommentResponse.java          # record(id, taskId, author, body, bodyText, visibility, mentions, editedAt, createdAt, version)
│   │   └── CreateCommentRequest.java     # record(Map<String, Object> body, String visibility) + YAVI Validator
│   ├── entity/
│   │   ├── Comment.java                  # proms.comments (@UuidGenerator VERSION_7)
│   │   ├── CommentMention.java           # proms.comment_mentions (@UuidGenerator VERSION_7)
│   │   └── CommentOutboxEvent.java       # proms.outbox_events (@GeneratedValue IDENTITY)
│   ├── mapper/
│   │   └── CommentMapper.java            # MapStruct (SPRING, IGNORE)
│   ├── repository/
│   │   ├── CommentRepository.java        # Level 2 @Query (keyset cursor + TaskCommentCountDto aggregation)
│   │   ├── CommentMentionRepository.java # Level 2 @Query (findByCommentIds)
│   │   └── CommentOutboxRepository.java  # JpaRepository<CommentOutboxEvent, Long>
│   └── service/
│       ├── CommentService.java           # API-20, API-21, Golden Stack Lookups
│       └── TipTapContentExtractor.java   # Ekstraksi bodyText, mention userIds, dan referensi #KEY-NUM
└── task/service/
    └── TaskService.java                  # Ganti commentCount=0 di toListItems dengan CommentRepository.countActiveGroupedByTaskIds
```

---

## 3. Data Model & Repository Specifications

### 3.1 Entities
1. **`Comment`** (`proms.comments`):
   - `@Id @UuidGenerator(style = UuidGenerator.Style.VERSION_7) private UUID id;`
   - `tenantId`, `taskId`, `authorId` (`UUID`, `nullable = false`)
   - `@JdbcTypeCode(SqlTypes.JSON) @Column(name = "body", nullable = false) private String body;`
   - `@Column(name = "body_text", nullable = false) private String bodyText = "";`
   - `@Column(name = "visibility", nullable = false) private String visibility = CommentVisibility.INTERNAL;`
   - `editedAt` (`Instant`), `createdAt` (`Instant`, `@PrePersist` fallback), `updatedAt` (`@Generated(event = EventType.UPDATE)`, `updatable = false`), `deletedAt` (`Instant`), `deletedBy` (`UUID`).
2. **`CommentMention`** (`proms.comment_mentions`):
   - `@Id @UuidGenerator(style = UuidGenerator.Style.VERSION_7) private UUID id;`
   - `tenantId` (`UUID`, `nullable = false`), `commentId` (`UUID`, `nullable = false`), `userId` (`UUID`), `referencedTask` (`UUID`).
   - Mematuhi constraint `comment_mentions_check`: hanya satu dari `userId` atau `referencedTask` yang non-null per baris.
3. **`CommentOutboxEvent`** (`proms.outbox_events`):
   - `@Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;`
   - `tenantId`, `eventType`, `aggregateId`, `@JdbcTypeCode(SqlTypes.JSON) String payload`, `actorId`, `occurredAt`.

### 3.2 Level 2 `@Query` Methods
1. **`CommentRepository`**:
   - `findLatestVisibleByTaskId(UUID taskId, boolean guestOnly, String clientVisibility, Limit limit)`:
     - `WHERE c.taskId = :taskId AND c.deletedAt IS NULL AND (:guestOnly = false OR c.visibility = :clientVisibility) ORDER BY c.createdAt DESC, c.id DESC`
   - `findOlderVisibleByTaskId(UUID taskId, boolean guestOnly, String clientVisibility, Instant cursorCreatedAt, UUID cursorId, Limit limit)`:
     - Kondisi sama ditambah `AND (c.createdAt < :cursorCreatedAt OR (c.createdAt = :cursorCreatedAt AND c.id < :cursorId))`
   - `countActiveGroupedByTaskIds(Collection<UUID> taskIds)` → `List<TaskCommentCountDto>`:
     - `SELECT new com.hyperdata.proms.module.work.client.dto.TaskCommentCountDto(c.taskId, COUNT(c.id)) FROM Comment c WHERE c.taskId IN :taskIds AND c.deletedAt IS NULL GROUP BY c.taskId`
2. **`CommentMentionRepository`**:
   - `findByCommentIds(Collection<UUID> commentIds)` → `List<CommentMention>`:
     - `WHERE m.commentId IN :commentIds`

---

## 4. API & Business Logic Specification

### 4.1 `API-20`: `GET /api/v1/tasks/{taskId}/comments`
- **Query Params**: `limit` (`Integer`, default `20`, di-clamp ke rentang `1..100`), `cursor` (`String`, Base64URL `"epochMillis|uuid"`). Cursor tidak valid → `422 VALIDATION`.
- **Flow**:
  1. `Task task = taskRepository.findActiveById(taskId)` (missing → `404 TASK_NOT_FOUND`).
  2. `BoardPermissionDto permission = boardClient.getPermission(task.getBoardId(), currentUser.userId())` (empty, atau `GUEST` pada task `!task.isSharedWithClient()` → `404 TASK_NOT_FOUND`).
  3. Decode cursor opsional `(cursorCreatedAt, cursorId)` dan query `limit + 1` baris.
  4. Ambil seluruh `CommentMention` untuk halaman ini lewat `commentMentionRepository.findByCommentIds(commentIds)`.
  5. Kumpulkan semua `authorId` dan `mention.getUserId()` (yang non-null), lalu panggil `UserClient.findSummariesByIds(userIds)` sekali (Golden Stack `Lookups`), dan konversi ke `TaskUserDto`.
  6. Kembalikan `RestResponse.ok(items, meta, Messages.get("comment.list.retrieved"))`. (`mentions` pada `CommentResponse` berisi daftar `TaskUserDto` dari user yang di-mention; `version` berasal dari `comment.getUpdatedAt()`).

### 4.2 `API-21`: `POST /api/v1/tasks/{taskId}/comments`
- **Headers**: `Authorization`, `X-Tenant`, optional `Idempotency-Key` (`String`).
- **Request**: `CreateCommentRequest(Map<String, Object> body, String visibility)` + YAVI:
  - `body` wajib non-null dan tidak kosong.
  - `visibility` jika non-null wajib dalam `CommentVisibility.ALL` (`internal`, `client`).
- **Flow**:
  1. Validasi `CreateCommentRequest.validator`.
  2. Cek `Task` aktif & `BoardPermissionDto` (IDOR check sama seperti `API-20`: bukan anggota atau guest pada `!sharedWithClient` → `404 TASK_NOT_FOUND`).
  3. Cek status board: `BoardStatus.ARCHIVED` → `409 BOARD_ARCHIVED`.
  4. Cek otorisasi role:
     - `BoardMemberRole.VIEWER` (dan bukan owner) → `403 FORBIDDEN_TASK_COMMENT`.
     - `BoardMemberRole.GUEST` (dan bukan owner): jika `request.visibility() != null && !CommentVisibility.CLIENT.equals(request.visibility())` → `403 FORBIDDEN_INTERNAL_COMMENT`; efektif `visibility = CommentVisibility.CLIENT`.
     - Role tulis lain → efektif `visibility = request.visibility() != null ? request.visibility() : CommentVisibility.INTERNAL`.
  5. Jalankan `TipTapContentExtractor.extract(request.body())`:
     - Menelusuri AST rekursif `content[]`:
       - Node `type = "mention"`: ambil `attrs.id` (jika UUID valid, tambahkan ke `mentionUserIds`) dan `attrs.label` (tambahkan `@label` ke `bodyText`).
       - Node `type = "text"`: tambahkan `text` ke `bodyText` dan scan pattern `#([A-Z]{2,5})-(\d+)` untuk referensi task.
       - Node blok (`paragraph`, `bulletList`, `orderedList`, `listItem`, `blockquote`, `codeBlock`, `hardBreak`) dipisah spasi/newline wajar agar `bodyText` terbaca rapi.
     - Validasi `bodyText` hasil ekstraksi tidak blank dan panjangnya ≤ `CommentLimits.MAX_BODY_TEXT_LENGTH` (jika blank → `422 VALIDATION`).
  6. Filter `mentionUserIds` terhadap anggota aktif board (`BoardClient.findMemberUserIds(task.getBoardId())`) dan resolve referensi task `#KEY-NUM` (via `TaskRepository.findActiveByNumber` + `BoardClient.findByIds` bila ada token referensi); referensi tidak valid diabaikan aman agar tidak melanggar FK DB.
  7. Dalam `@Transactional`:
     - Simpan `Comment` (`saveAndFlush` + `entityManager.refresh` agar `createdAt`/`updatedAt` sinkron dengan DB).
     - Simpan `List<CommentMention>` (satu baris per user mention unik + satu baris per referenced task unik).
     - Simpan `TaskActivities` (`action = TaskActivityAction.COMMENTED`, `actorId = userId`).
     - Simpan `CommentOutboxEvent` (`eventType = CommentOutboxEventType.COMMENT_ADDED`, `aggregateId = saved.getId()`, payload JSON `{commentId, taskId, boardId, visibility, mentionUserIds}`).
  8. Kembalikan `RestResponse.created(enrichedResponse, Messages.get("comment.created.success"))` (HTTP 201).

---

## 5. Localization & Constants

Tambahkan key di [`comment.properties`](../../../src/main/resources/messages/proms/comment.properties) & [`comment_en.properties`](../../../src/main/resources/messages/proms/comment_en.properties) (auto-discovered oleh `LocalizationConfig`):
- `comment.list.retrieved`
- `comment.created.success`
- `comment.error.forbidden`
- `comment.error.internal_forbidden`
- `comment.error.empty_body`
- `comment.error.invalid_cursor`

---

## 6. Testing & Verification

1. **Unit & Controller Tests**:
   - `TipTapContentExtractorTest`: parsing node `mention`, `text`, nested `paragraph`/`list`, `#NB-12`, serta empty/whitespace document.
   - `CommentServiceTest`: `API-20` (member, guest filter `client`, non-member 404, keyset cursor, Golden Stack mentions), `API-21` (member/admin/pm, guest allowed `client` & rejected `internal` 403, viewer 403, archived 409, empty body 422, activity `commented` + outbox `CommentAdded`).
   - `CommentControllerTest` (`standaloneSetup`): `GET` 200, `POST` 201, validasi `422`, `Idempotency-Key`.
   - `TaskServiceTest`: verifikasi `toListItems` mengisi `commentCount` dari `CommentRepository.countActiveGroupedByTaskIds`.
2. **Quality Gates**:
   - `./mvnw test -Dtest="com.hyperdata.proms.module.work.**.*Test"`
   - `./mvnw test -Dtest="ArchitectureTest,OpenApiConfigTest"`
   - `./mvnw spotless:apply && ./mvnw spotless:check`
