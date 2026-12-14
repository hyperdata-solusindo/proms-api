# Design Spec: Inbox & Notifications Module (`API-05`–`API-08`, `API-30`, `API-31`, `API-71`)

**Date**: 2026-12-15
**Status**: Approved Design
**Sources**:
- Google Drive: `Kontrak-API-Mobile-PROMS-v1.1-per-layar.docx` (2026-12-11) & `mobile-v1-api-contract.xlsx` (2026-11-23)
- Repository mapping: `docs/mobile-v1-api-mapping-spring.md`
- Database baseline: `src/main/resources/db/changelog/changes/04-proms-tables.sql` (`proms.notifications`, `proms.user_preferences`, `proms.outbox_events`)

---

## 1. Overview & Agreed Decisions

Implements the **Inbox & Notifications** backend endpoints in `com.hyperdata.proms.module.collaboration.notification` (Java 21, Spring Boot 4.1.x, 2-Layer Modular Monolith):

| API ID | Method & Path | Purpose |
|---|---|---|
| `API-05` | `GET /api/v1/inbox` | Cursor-paginated notifications list with filter tabs, search, date range, snooze filter, and summary counts |
| `API-06` | `PATCH /api/v1/inbox/{notificationId}` | Update read state, archive state, or snooze timestamp (`null` = cancel snooze) |
| `API-07` | `POST /api/v1/inbox/read-all` | Mark all unread non-archived notifications for current user as read |
| `API-08` | `POST /api/v1/inbox/{notificationId}/decision` | Approve or reject an `approval` notification |
| `API-30` | `GET /api/v1/me/notification-settings` | Retrieve current user's notification preferences (`sound`, `desktop`, `types`, `quietHours`, `muteWeekends`, `version`) |
| `API-31` | `PATCH /api/v1/me/notification-settings` | Partially update notification preferences with optimistic concurrency (`If-Match`) |
| `API-71` | `POST /api/v1/me/notification-settings/test` | Enqueue `NotificationTestRequested` outbox event (rate limited 1x/minute per user) |

### Locked Design Decisions
1. **`API-08` Scope**: Updates **only** the `proms.notifications` row (`decision`, `decision_reason`, `read_at`). It does **not** mutate `expense`, `timesheet`, or `deliverable` entities and does **not** invoke `TaskClient.applyApproval`. Consequently, `API-08` lives in `collaboration.notification` alongside `API-05`–`API-07` without creating any cross-module cycle.
2. **`API-06` Concurrency & Schema**: No DDL migration is added to `proms.notifications` (`updated_at` does not exist in `04-proms-tables.sql`). `API-06` operates without `If-Match`.
3. **`API-30` / `API-31` Payload Schema**: Follows `.docx` v1.1 (`sound`, `desktop`, `types`, `quietHours`, `muteWeekends`, `version`). `API-32`/`API-33` (push devices) are excluded from v1; `API-45` (`/broadcasting/auth`) belongs to a separate `collaboration.realtime` plan.

---

## 2. Architecture & Package Layout

### 2.1 Module Structure (`com.hyperdata.proms.module.collaboration`)
```text
com.hyperdata.proms.module.collaboration/
├── client/
│   ├── contract/
│   │   └── NotificationClient.java             # Public contract (getUnreadCount / future consumers)
│   ├── dto/
│   │   └── NotificationUnreadSummaryDto.java   # Immutable Java 21 record
│   └── impl/
│       └── NotificationClientImpl.java         # @Component implementing NotificationClient
└── notification/
    ├── constant/
    │   ├── NotificationType.java               # mention, assigned, status, due, approval, form, milestone, comment, board_member, feedback, standup (+ ALL tab alias)
    │   ├── NotificationDecision.java           # approved, rejected
    │   ├── ApprovalEntityType.java             # expense, timesheet, deliverable
    │   ├── NotificationErrorCode.java          # NOTIFICATION_NOT_FOUND, BR-NT-INVALID-DECISION, BR-NT-REASON-REQUIRED, NOTIFICATION_ALREADY_DECIDED
    │   ├── NotificationLimits.java             # DEFAULT_LIMIT=20, MAX_LIMIT=100, TEST_RATE_LIMIT_PER_MIN=1
    │   └── NotificationOutboxEventType.java    # NotificationTestRequested
    ├── controller/
    │   ├── InboxApi.java                       # OpenAPI + HTTP mapping for /api/v1/inbox**
    │   ├── InboxController.java                # @RestController implements InboxApi
    │   ├── NotificationSettingsApi.java        # OpenAPI + HTTP mapping for /api/v1/me/notification-settings**
    │   └── NotificationSettingsController.java # @RestController implements NotificationSettingsApi
    ├── dto/                                    # Java 21 records + YAVI Validator + @Schema
    ├── entity/
    │   ├── Notification.java                   # Maps proms.notifications
    │   ├── UserPreference.java                 # Maps proms.user_preferences (composite key UserPreferenceId)
    │   ├── UserPreferenceId.java               # @Embeddable (tenantId, userId)
    │   └── NotificationOutboxEvent.java        # Maps proms.outbox_events for NotificationTestRequested
    ├── mapper/
    │   └── NotificationMapper.java             # MapStruct mapper (SPRING, IGNORE)
    ├── repository/
    │   ├── NotificationRepository.java         # Level 2 @Query JPQL + DTO projections + native/JPQL cursor
    │   ├── UserPreferenceRepository.java       # Level 2 @Query + JpaRepository
    │   └── NotificationOutboxRepository.java   # JpaRepository<NotificationOutboxEvent, Long>
    └── service/
        ├── InboxService.java                   # API-05, API-06, API-07, API-08 + Golden Stack enrichment
        └── NotificationSettingsService.java    # API-30, API-31, API-71 + ConcurrencyGuard + RateLimitService
```

### 2.2 Cross-Module Client Contracts (Golden Stack, Anti-N+1)
Modules outside `collaboration` are accessed **strictly** via `client/contract` and `client/dto`:
1. **`UserClient`** (`module.identity.client.contract`):
   - Reuses `List<UserSummaryDto> findSummariesByIds(Collection<UUID> userIds)`.
   - Maps `id` and `name` → `actor.fullName`. **Never exposes `email`**.
2. **`BoardClient`** (`module.work.client.contract`):
   - **Add**: `List<BoardSummaryDto> findByIds(Collection<UUID> boardIds)` (uses new `BoardRepository.findActiveByIds`).
   - **Add**: `Map<UUID, BoardPermissionDto> getPermissions(Collection<UUID> boardIds, UUID userId)` (batch fetches active boards + `BoardMemberRepository.findRolesByUserAndBoardIds(userId, boardIds)` to compute `canDecide` without N+1 queries).
   - `API-08` uses `BoardClient.getPermission(boardId, userId)` for single-notification `timesheet` / `deliverable` authorization.
3. **`TaskClient`** (`module.work.client.contract`):
   - **Add**: `TaskRefDto(UUID id, String key, String title)` in `module.work.client.dto`.
   - **Add**: `List<TaskRefDto> findRefsByIds(Collection<UUID> taskIds)` in `TaskClient` & `TaskClientImpl`.
   - `TaskClientImpl` injects `TaskRepository` and `BoardRepository` (same `work` domain, avoiding circular bean dependency with `BoardClientImpl` / `BoardService`) to build `key = board.getKey() + "-" + task.getNumber()`.
4. **`TenantClient`** (`module.platform.client.contract`):
   - Reuses `Optional<TenantDetailDto> getTenantDetail(UUID tenantId)` to resolve `ZoneId` for `from` / `to` `LocalDate` filters in `GET /api/v1/inbox`.

---

## 3. Data Model & Repository Rules

1. **`proms.notifications`** (`Notification`):
   - UUIDv7 `@UuidGenerator(style = UuidGenerator.Style.VERSION_7)` on `id`.
   - `@PrePersist` sets `createdAt` if null.
   - Read-only / mutable columns: `readAt`, `snoozedUntil`, `archivedAt`, `decision`, `decisionReason`.
   - All repository queries use **Level 2 `@Query`** (Java Text Blocks) and **Java 21 Record DTO projections** (`NotificationTypeCountDto(String type, long unreadCount, long totalCount)`) — zero `Object[]` returns, zero `OrderBy`/`DeletedAt` in derived names.
2. **`proms.user_preferences`** (`UserPreference` + `@EmbeddedId UserPreferenceId(tenantId, userId)`):
   - `notificationSettings` mapped as `@JdbcTypeCode(SqlTypes.JSON)` (`String` or typed JSON map via Jackson `ObjectMapper`).
   - `updatedAt` marked `@Generated(event = EventType.UPDATE)` + `@Column(name = "updated_at", nullable = false, updatable = false)` so Hibernate re-reads the DB value updated by trigger `platform.touch_updated_at()`.
3. **`proms.outbox_events`** (`NotificationOutboxEvent`):
   - `@Id @GeneratedValue(strategy = GenerationType.IDENTITY)` (`Long id` identity column per `04-proms-tables.sql`).
   - `API-71` inserts `tenantId`, `eventType = "NotificationTestRequested"`, `aggregateId = currentUser.userId()`, `payload = "{}"`, `actorId = currentUser.userId()`, `occurredAt = Instant.now()`.

---

## 4. API & Business Logic Specification

### 4.1 `API-05`: `GET /api/v1/inbox`
- **Query Params** (`InboxFilterRequest` record + YAVI):
  - `type`: optional, must be in `NotificationType.FILTER_VALUES` (`all` treated as unfiltered).
  - `unreadOnly`: optional `Boolean` (default `false`).
  - `q`: optional `String` (case-insensitive `ILIKE` on `payload->>'text'`).
  - `from`, `to`: optional `LocalDate` (`YYYY-MM-DD`, interpreted in tenant timezone: `[from 00:00, (to+1) 00:00)` UTC). YAVI validates `from <= to` when both present.
  - `snoozed`: optional `Boolean` (default `false`). When `false`, `(snoozed_until IS NULL OR snoozed_until <= now())`; when `true`, `snoozed_until > now()`.
  - `limit`: optional `Integer` (default `20`, range `1..100`).
  - `cursor`: optional opaque Base64URL cursor encoding `createdAt` + `id` (`"createdAt|uuid"`). Invalid cursor → `422 VALIDATION`.
- **Response (`200 OK`)**:
  - `data`: `List<NotificationItemResponse>` (`id`, `type`, `actor`, `board`, `task`, `text`, `snippet`, `groupCount`, `read`, `snoozedUntil`, `approval`, `createdAt`).
  - `meta`: `InboxMetaResponse(nextCursor, unreadCount, snoozedCount, typeCounts)` via `RestResponse.ok(items, meta, Messages.get("inbox.list.retrieved"))`.
- **Approval `canDecide` calculation**:
  - Computed only when `type == "approval"` and `decision == null` and `archivedAt == null`:
    - `expense` (or `null` entityType): `workspaceRole` ∈ `{"owner", "finance"}`.
    - `timesheet`: `workspaceRole == "owner"` OR board role for `boardId` is `"pm"`.
    - `deliverable`: board role for `boardId` ∈ `{"admin", "pm", "guest"}` (or board owner).

### 4.2 `API-06`: `PATCH /api/v1/inbox/{notificationId}`
- **Request**: `UpdateNotificationRequest(Boolean read, Boolean archived, Optional<Instant> snoozedUntil)`
  - `snoozedUntil == null` → field omitted (keep existing `snoozedUntil`).
  - `snoozedUntil.isEmpty()` → JSON explicitly sent `"snoozedUntil": null` (clear `snoozedUntil`).
  - `snoozedUntil.isPresent()` → set `snoozedUntil`.
  - YAVI rejects empty patch (all three absent) with `422 VALIDATION`.
- **Rules**:
  - Fetch by `id = notificationId AND recipientId = currentUser.userId()`. Missing → `404 NOTIFICATION_NOT_FOUND` (IDOR defense).
  - `read == true` sets `readAt = COALESCE(readAt, now)`; `read == false` sets `readAt = null`.
  - `archived == true` sets `archivedAt = now`; `archived == false` sets `archivedAt = null`.
- **Response (`200 OK`)**: Single `NotificationItemResponse`, `Messages.get("inbox.notification.updated")`.

### 4.3 `API-07`: `POST /api/v1/inbox/read-all`
- **Rules**: Updates all rows for `recipientId = currentUser.userId()` where `readAt IS NULL AND archivedAt IS NULL`.
- **Response (`200 OK`)**: `ReadAllNotificationsResponse(int updatedCount)`, `Messages.get("inbox.read_all.success")`.

### 4.4 `API-08`: `POST /api/v1/inbox/{notificationId}/decision`
- **Headers**: `Authorization`, `X-Tenant`, optional `Idempotency-Key` (validated if provided: 8–128 chars, cached/deduplicated via Redis or accepted header per repo standard — if Redis idempotency cache is added in service using `StringRedisTemplate` with tenant+user+key prefix and 24h TTL, duplicate requests replay the stored `NotificationItemResponse`).
- **Request**: `DecideNotificationRequest(String decision, String reason)` + YAVI:
  - `decision` required, must be `approved` or `rejected` (else `422 BR-NT-INVALID-DECISION`).
  - `reason` required non-blank when `decision == "rejected"` (else `422 BR-NT-REASON-REQUIRED`).
- **Rules**:
  - Lookup notification by `id` and `recipientId = currentUser.userId()` → missing gives `404 NOTIFICATION_NOT_FOUND`.
  - Check `type == "approval"` → else `422 BR-NT-INVALID-DECISION`.
  - Check `decision == null` → else `409 NOTIFICATION_ALREADY_DECIDED`.
  - Check authorization (`canDecide`) → else `403 FORBIDDEN`.
  - Persist `decision`, `decisionReason`, `readAt = COALESCE(readAt, now)`.
- **Response (`200 OK`)**: Updated `NotificationItemResponse` with `approval` block; `Messages.get("inbox.decision.approved")` or `Messages.get("inbox.decision.rejected")`.

### 4.5 `API-30` & `API-31`: `GET` / `PATCH /api/v1/me/notification-settings`
- **Response DTO (`NotificationSettingsResponse`)**:
  - `boolean sound` (default `true`)
  - `boolean desktop` (default `true`)
  - `Map<String, Boolean> types` (defaults: `mention=true, assigned=true, approval=true, due=true`)
  - `QuietHoursDto quietHours` (`boolean enabled`, `String from`, `String to`; default `false, "22:00", "07:00"`)
  - `boolean muteWeekends` (default `false`)
  - `@VersionEpochSchema Instant version` (from `user_preferences.updated_at`, or `null` if no row persisted yet)
- **`PATCH` Rules (`UpdateNotificationSettingsRequest`)**:
  - YAVI validates `quietHours.from` / `quietHours.to` match `HH:mm` (`00:00`–`23:59`) when provided, `types` keys are non-blank, and at least one field is present.
  - If `UserPreference` row exists: `ConcurrencyGuard.requireMatch(pref.getUpdatedAt(), () -> getSettings(currentUser))` validates `If-Match` (returns `428 IF_MATCH_REQUIRED` or `409 STALE_VERSION` with `error.current`).
  - Merges partial fields into existing settings JSON and saves (`flush()` so `@Generated(UPDATE)` refreshes `updatedAt`).

### 4.6 `API-71`: `POST /api/v1/me/notification-settings/test`
- **Rules**:
  - Checks per-user rate limit via `RateLimitService.tryAcquire(new RateLimitTarget("notif-test:" + tenantId + ":" + userId, 1, 1, Duration.ofMinutes(1), 0))`.
  - If `!result.allowed()`: throws `BusinessException(CommonErrorCode.RATE_LIMIT_EXCEEDED, Messages.get("notification.test.rate_limited"), HttpStatus.TOO_MANY_REQUESTS)`.
  - Inserts `NotificationTestRequested` into `proms.outbox_events`.
- **Response (`200 OK`)**: `RestResponse.ok(null, Messages.get("notification.test.sent"))`.

---

## 5. Verification Strategy
- **Unit Tests (JUnit 5 + Mockito, BDD `@DisplayName`)**:
  - `InboxServiceTest`: listing, cursor pagination, snoozed filter, date range conversion, `Lookups` enrichment (no email leaked), `canDecide` matrix, `API-06` partial updates & `snoozedUntil: null`, `API-07` read-all count, `API-08` validation/403/404/409/200 + idempotency.
  - `NotificationSettingsServiceTest`: default settings when row absent, `PATCH` partial merge + `ConcurrencyGuard` 409/428, `API-71` outbox write & 429 rate limit.
  - `BoardClientImplTest` & `TaskClientImplTest`: unit tests for new batch methods `findByIds`, `getPermissions`, `findRefsByIds`.
- **Controller Tests (`MockMvcBuilders.standaloneSetup` + `GlobalExceptionHandler`)**:
  - `InboxControllerTest` & `NotificationSettingsControllerTest`.
- **Quality Gates**:
  - `./mvnw spotless:apply`
  - `./mvnw test -Dtest="com.hyperdata.proms.module.collaboration.notification.*Test,com.hyperdata.proms.module.work.client.*Test,*ArchitectureTest*"`
