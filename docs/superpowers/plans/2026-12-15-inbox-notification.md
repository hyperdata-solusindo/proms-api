# Inbox & Notifications Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Implement the Inbox & Notifications module (`API-05`, `API-06`, `API-07`, `API-08`, `API-30`, `API-31`, `API-71`) in `com.hyperdata.proms.module.collaboration.notification` with Golden Stack cross-module lookups and full unit/controller/ArchUnit verification.

**Architecture:** All 7 endpoints live inside `com.hyperdata.proms.module.collaboration.notification` (plus public SDK `module.collaboration.client`) reusing existing PostgreSQL tables `proms.notifications`, `proms.user_preferences`, and `proms.outbox_events`. Cross-module enrichment uses `UserClient`, `TenantClient`, and newly added batch lookup methods on `BoardClient` and `TaskClient` via `Lookups`. `API-08` updates only `proms.notifications`, `API-06` runs without `If-Match` (no `updated_at` column), and `API-30`/`API-31` implement the `.docx` v1.1 settings schema (`sound`, `desktop`, `types`, `quietHours`, `muteWeekends`, `version`).

**Tech Stack:** Java 21, Spring Boot 4.1.x, PostgreSQL 16, JPA/Hibernate 7, YAVI, MapStruct, Bucket4j + Redis (`RateLimitService`), OpenAPI/Scalar, JUnit 5 + Mockito + MockMvc (`standaloneSetup`).

**Spec:** [`docs/superpowers/specs/2026-12-15-inbox-notification-design.md`](../specs/2026-12-15-inbox-notification-design.md)

## Global Constraints

- Place code strictly inside `com.hyperdata.proms.module.collaboration.notification` and `com.hyperdata.proms.module.collaboration.client` (plus batch lookup extensions in `module.work.client` / `module.work.board`).
- Never return JPA `@Entity` from Controllers or Client Contracts; all DTOs must be Java 21 `record`.
- Entities must use `@Getter`, `@Setter`, `@NoArgsConstructor`, `@AllArgsConstructor(access = AccessLevel.PROTECTED)` — never `@Data`. UUID PKs use `@UuidGenerator(style = UuidGenerator.Style.VERSION_7)`.
- Cross-module calls must use `client/contract` and `client/dto` only, enriched via `Lookups` (no cross-module SQL JOINs, no client calls inside loops).
- Never expose actor email in `API-05` / `API-06` / `API-08` responses.
- Repositories must follow 3-level query rules: no `OrderBy`, no `DeletedAt`, max 1 `And` in derived names; no raw `Object[]` returns.
- Zero Magic Strings: all types, decisions, roles, error codes, and defaults in `constant/`; all user-facing messages resolved via `Messages.get(...)` from `src/main/resources/messages/collaboration/notification*.properties`.
- Never auto-commit (`git commit`) or push (`git push`).

---

### Task 1: Branch Setup, i18n Bundles, and Domain Constants

**Files:**
- Create: `src/main/resources/messages/collaboration/notification.properties`
- Create: `src/main/resources/messages/collaboration/notification_en.properties`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/constant/NotificationType.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/constant/NotificationDecision.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/constant/ApprovalEntityType.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/constant/NotificationErrorCode.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/constant/NotificationLimits.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/constant/NotificationOutboxEventType.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/constant/NotificationSettingDefaults.java`
- Test: `src/test/java/com/hyperdata/proms/module/collaboration/notification/constant/NotificationConstantsTest.java`

**Interfaces:**
- Produces: `NotificationType`, `NotificationDecision`, `ApprovalEntityType`, `NotificationErrorCode`, `NotificationLimits`, `NotificationOutboxEventType`, `NotificationSettingDefaults`

- [ ] **Step 1: Create feature branch from `dev`**

Run: `rtk git checkout dev && rtk git checkout -b feat/inbox-notification`

- [ ] **Step 2: Write failing test verifying constant sets and non-empty message keys**

```java
package com.hyperdata.proms.module.collaboration.notification.constant;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

@DisplayName("NotificationConstants & i18n Bundle Tests")
class NotificationConstantsTest {

    @Test
    @DisplayName("GIVEN NotificationType constants WHEN checking ALLOWED_TYPES THEN contains all 11 DB notification types")
    void givenNotificationTypes_whenCheckingAllowedTypes_thenContainsAllDbTypes() {
        assertThat(NotificationType.ALLOWED_TYPES).containsExactlyInAnyOrder(
            "mention", "assigned", "status", "due", "approval",
            "form", "milestone", "comment", "board_member", "feedback", "standup");
        assertThat(NotificationType.FILTER_VALUES).contains("all");
    }

    @Test
    @DisplayName("GIVEN notification i18n bundles WHEN resolving Indonesian and English keys THEN all keys exist")
    void givenNotificationI18nBundles_whenResolvingKeys_thenAllKeysExist() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasenames("messages/collaboration/notification");
        source.setDefaultEncoding("UTF-8");

        String[] keys = {
            "inbox.list.retrieved",
            "inbox.notification.updated",
            "inbox.read_all.success",
            "inbox.decision.approved",
            "inbox.decision.rejected",
            "inbox.error.not_found",
            "inbox.error.invalid_cursor",
            "inbox.error.patch_empty",
            "inbox.error.invalid_decision",
            "inbox.error.reason_required",
            "inbox.error.already_decided",
            "inbox.error.decision_forbidden",
            "notification.settings.retrieved",
            "notification.settings.updated",
            "notification.settings.empty_patch",
            "notification.settings.invalid_quiet_hours",
            "notification.test.sent",
            "notification.test.rate_limited"
        };
        for (String key : keys) {
            assertThat(source.getMessage(key, null, new Locale("id"))).isNotBlank();
            assertThat(source.getMessage(key, null, Locale.ENGLISH)).isNotBlank();
        }
    }
}
```

- [ ] **Step 3: Run test to verify it fails**

Run: `rtk ./mvnw test -Dtest="NotificationConstantsTest"`
Expected: FAIL (classes and property files do not exist yet).

- [ ] **Step 4: Create i18n property files and constant classes**

`src/main/resources/messages/collaboration/notification.properties`:
```properties
inbox.list.retrieved=Berhasil
inbox.notification.updated=Notifikasi diperbarui
inbox.read_all.success=Semua notifikasi ditandai dibaca
inbox.decision.approved=Permintaan disetujui
inbox.decision.rejected=Permintaan ditolak
inbox.error.not_found=Notifikasi tidak ditemukan
inbox.error.invalid_cursor=Format cursor halaman tidak valid
inbox.error.patch_empty=Minimal satu field perubahan harus diisi
inbox.error.invalid_decision=Keputusan atau tipe notifikasi approval tidak valid
inbox.error.reason_required=Alasan wajib diisi saat menolak permintaan
inbox.error.already_decided=Permintaan approval sudah diputuskan sebelumnya
inbox.error.decision_forbidden=Anda tidak memiliki hak untuk memutuskan permintaan ini
notification.settings.retrieved=Berhasil
notification.settings.updated=Pengaturan disimpan
notification.settings.empty_patch=Minimal satu field pengaturan harus diisi
notification.settings.invalid_quiet_hours=Format jam quiet hours harus HH:mm
notification.test.sent=Notifikasi uji dikirim
notification.test.rate_limited=Terlalu banyak permintaan notifikasi uji, coba lagi dalam 1 menit
```

`src/main/resources/messages/collaboration/notification_en.properties`:
```properties
inbox.list.retrieved=Success
inbox.notification.updated=Notification updated
inbox.read_all.success=All notifications marked as read
inbox.decision.approved=Request approved
inbox.decision.rejected=Request rejected
inbox.error.not_found=Notification not found
inbox.error.invalid_cursor=Invalid pagination cursor
inbox.error.patch_empty=At least one field must be provided
inbox.error.invalid_decision=Invalid approval decision or notification type
inbox.error.reason_required=Reason is required when rejecting a request
inbox.error.already_decided=Approval request has already been decided
inbox.error.decision_forbidden=You are not allowed to decide this request
notification.settings.retrieved=Success
notification.settings.updated=Settings saved
notification.settings.empty_patch=At least one setting field must be provided
notification.settings.invalid_quiet_hours=Quiet hours time must use HH:mm format
notification.test.sent=Test notification sent
notification.test.rate_limited=Too many test notification requests, try again in 1 minute
```

Create `constant/` classes (`public final class` with private constructors):
- `NotificationType`: `ALL = "all"`, `MENTION = "mention"`, `ASSIGNED = "assigned"`, `STATUS = "status"`, `DUE = "due"`, `APPROVAL = "approval"`, `FORM = "form"`, `MILESTONE = "milestone"`, `COMMENT = "comment"`, `BOARD_MEMBER = "board_member"`, `FEEDBACK = "feedback"`, `STANDUP = "standup"`, `ALLOWED_TYPES` (`Set<String>` of the 11 DB types), `FILTER_VALUES` (`Set<String>` including `ALL`).
- `NotificationDecision`: `APPROVED = "approved"`, `REJECTED = "rejected"`, `ALLOWED_DECISIONS` (`Set<String>`).
- `ApprovalEntityType`: `EXPENSE = "expense"`, `TIMESHEET = "timesheet"`, `DELIVERABLE = "deliverable"`, `WORKSPACE_ROLE_OWNER = "owner"`, `WORKSPACE_ROLE_FINANCE = "finance"`.
- `NotificationErrorCode`: `NOTIFICATION_NOT_FOUND = "NOTIFICATION_NOT_FOUND"`, `BR_NT_INVALID_DECISION = "BR-NT-INVALID-DECISION"`, `BR_NT_REASON_REQUIRED = "BR-NT-REASON-REQUIRED"`, `NOTIFICATION_ALREADY_DECIDED = "NOTIFICATION_ALREADY_DECIDED"`.
- `NotificationLimits`: `DEFAULT_LIMIT = 20`, `MAX_LIMIT = 100`, `MIN_LIMIT = 1`, `IDEMPOTENCY_KEY_MIN = 8`, `IDEMPOTENCY_KEY_MAX = 128`, `TEST_RATE_LIMIT_CAPACITY = 1L`, `TEST_RATE_LIMIT_REFILL_MINUTES = 1L`, `TEST_RATE_LIMIT_PREFIX = "notif-test:"`, `DECISION_IDEMPOTENCY_PREFIX = "notif-decision:"`.
- `NotificationOutboxEventType`: `NOTIFICATION_TEST_REQUESTED = "NotificationTestRequested"`.
- `NotificationSettingDefaults`: `DEFAULT_SOUND = true`, `DEFAULT_DESKTOP = true`, `DEFAULT_QUIET_ENABLED = false`, `DEFAULT_QUIET_FROM = "22:00"`, `DEFAULT_QUIET_TO = "07:00"`, `DEFAULT_MUTE_WEEKENDS = false`, `DEFAULT_TYPES = Map.of("mention", true, "assigned", true, "approval", true, "due", true)`, `TIME_PATTERN = Pattern.compile("^([01]\\d|2[0-3]):[0-5]\\d$")`.

- [ ] **Step 5: Run test to verify it passes**

Run: `rtk ./mvnw test -Dtest="NotificationConstantsTest"`
Expected: PASS

---

### Task 2: Cross-Module Batch Lookups (`BoardClient` & `TaskClient`)

**Files:**
- Modify: `src/main/java/com/hyperdata/proms/module/work/board/repository/BoardRepository.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/client/contract/BoardClient.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/client/impl/BoardClientImpl.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/client/dto/TaskRefDto.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/client/contract/TaskClient.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/client/impl/TaskClientImpl.java`
- Modify: `src/test/java/com/hyperdata/proms/module/work/client/BoardClientImplTest.java`
- Modify: `src/test/java/com/hyperdata/proms/module/work/client/TaskClientImplTest.java`

**Interfaces:**
- Produces on `BoardClient`:
  - `List<BoardSummaryDto> findByIds(Collection<UUID> boardIds)`
  - `Map<UUID, BoardPermissionDto> getPermissions(Collection<UUID> boardIds, UUID userId)`
- Produces on `TaskClient`:
  - `TaskRefDto(UUID id, String key, String title)`
  - `List<TaskRefDto> findRefsByIds(Collection<UUID> taskIds)`

- [ ] **Step 1: Add failing tests in `BoardClientImplTest` and `TaskClientImplTest`**

In `BoardClientImplTest.java`, add tests for:
- `findByIds` returning empty list on empty/null input and mapped `BoardSummaryDto` list when active boards exist.
- `getPermissions` returning `Map<UUID, BoardPermissionDto>` for owner and board members in one batch without per-board queries.

In `TaskClientImplTest.java`, convert to `@ExtendWith(MockitoExtension.class)` with `@Mock TaskRepository`, `@Mock BoardRepository`, `@InjectMocks TaskClientImpl`, preserve existing stub tests (`getTasksByBoard`, `createTask`), and add:
- `findRefsByIds` returning `List<TaskRefDto>` with formatted `key = board.getKey() + "-" + task.getNumber()`.

- [ ] **Step 2: Run tests to verify they fail**

Run: `rtk ./mvnw test -Dtest="BoardClientImplTest,TaskClientImplTest"`
Expected: FAIL (methods and `TaskRefDto` do not exist yet).

- [ ] **Step 3: Implement `BoardRepository.findActiveByIds`, `BoardClient` / `BoardClientImpl` batch methods, and `TaskRefDto` / `TaskClient` / `TaskClientImpl.findRefsByIds`**

In `BoardRepository.java`:
```java
@Query("""
        SELECT b FROM Board b
        WHERE b.id IN :ids
          AND b.deletedAt IS NULL
    """)
List<Board> findActiveByIds(@Param("ids") Collection<UUID> ids);
```

In `BoardClientImpl.java`:
- `findByIds(Collection<UUID> boardIds)`: guard `null`/`isEmpty()`, query `boardRepository.findActiveByIds(boardIds)`, map to `BoardSummaryDto`.
- `getPermissions(Collection<UUID> boardIds, UUID userId)`: guard `null`/`isEmpty()`, fetch `boardRepository.findActiveByIds(boardIds)` and `boardMemberRepository.findRolesByUserAndBoardIds(userId, boardIds)` (already exists in `BoardMemberRepository`), convert role list via `Lookups.toMap(roles, BoardMemberRoleDto::boardId, BoardMemberRoleDto::role)`, and build `Map<UUID, BoardPermissionDto>` for boards where user is `owner` or has a member role.

In `TaskRefDto.java`:
```java
package com.hyperdata.proms.module.work.client.dto;

import java.util.UUID;

public record TaskRefDto(UUID id, String key, String title) {
}
```

In `TaskClientImpl.java` (inject `private final TaskRepository taskRepository;` and `private final BoardRepository boardRepository;` — stays within `work` domain so zero Spring bean cycle with `BoardService`):
- `findRefsByIds(Collection<UUID> taskIds)`: guard `null`/`isEmpty()`, fetch `List<Task> tasks = taskRepository.findActiveByIds(taskIds)`, extract `boardIds` with `Lookups.extractIds(tasks, Task::getBoardId)`, load boards with `boardRepository.findActiveByIds(boardIds)` → `Lookups.toMap(boards, Board::getId, Board::getKey)`, return `TaskRefDto(t.getId(), boardKey != null ? boardKey + "-" + t.getNumber() : String.valueOf(t.getNumber()), t.getTitle())`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `rtk ./mvnw test -Dtest="BoardClientImplTest,TaskClientImplTest"`
Expected: PASS

---

### Task 3: JPA Entities & Repositories (`Notification`, `UserPreference`, `NotificationOutboxEvent`)

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/entity/Notification.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/entity/UserPreferenceId.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/entity/UserPreference.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/entity/NotificationOutboxEvent.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/dto/NotificationTypeCountDto.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/repository/NotificationRepository.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/repository/UserPreferenceRepository.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/repository/NotificationOutboxRepository.java`

**Interfaces:**
- Produces:
  - `NotificationRepository`:
    - `Optional<Notification> findByIdAndRecipientId(UUID id, UUID recipientId)` (Level 1 derived, 1 `And` = allowed)
    - `@Query List<NotificationTypeCountDto> countActiveByRecipientGroupedByType(UUID recipientId)`
    - `@Query long countSnoozedByRecipient(UUID recipientId, Instant now)`
    - `@Modifying @Query int markAllAsReadByRecipient(UUID recipientId, Instant readAt)`
    - `@Query(nativeQuery = true) List<Notification> findInboxPage(...)` (supports `payload->>'text' ILIKE`, `snoozed` branch, keyset cursor `(created_at, id) < (:cursorCreatedAt, :cursorId)`, and `LIMIT :limitPlusOne` — returns `Notification` entities, zero `Object[]`)
  - `UserPreferenceRepository`: `Optional<UserPreference> findByIdTenantIdAndIdUserId(UUID tenantId, UUID userId)` (or `findById(UserPreferenceId)`)
  - `NotificationOutboxRepository`: `save(NotificationOutboxEvent)`

- [ ] **Step 1: Create entities (`Notification`, `UserPreferenceId`, `UserPreference`, `NotificationOutboxEvent`)**

Key entity rules:
- `Notification`: `@Table(name = "notifications", schema = "proms")`, `@Getter`, `@Setter`, `@NoArgsConstructor`, `@AllArgsConstructor(access = AccessLevel.PROTECTED)` (NO `@Data`), `@Id @UuidGenerator(style = UuidGenerator.Style.VERSION_7) private UUID id;`, `@JdbcTypeCode(SqlTypes.JSON) @Column(name = "payload", nullable = false) private String payload = "{}";`, `@PrePersist` sets `createdAt = Instant.now()` if null.
- `UserPreferenceId`: `@Embeddable` `Serializable` record/class with `tenantId` (`UUID`) and `userId` (`UUID`), `equals`/`hashCode`.
- `UserPreference`: `@Table(name = "user_preferences", schema = "proms")`, `@EmbeddedId private UserPreferenceId id;`, `@JdbcTypeCode(SqlTypes.JSON) @Column(name = "notification_settings", nullable = false) private String notificationSettings = "{}";`, `@Generated(event = EventType.UPDATE) @Column(name = "updated_at", nullable = false, updatable = false) private Instant updatedAt = Instant.now();`.
- `NotificationOutboxEvent`: `@Table(name = "outbox_events", schema = "proms")`, `@Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;`, `tenantId`, `eventType`, `aggregateId`, `@JdbcTypeCode(SqlTypes.JSON) payload`, `actorId`, `occurredAt`.

- [ ] **Step 2: Create `NotificationTypeCountDto` and the 3 repositories**

```java
package com.hyperdata.proms.module.collaboration.notification.dto;

public record NotificationTypeCountDto(String type, long unreadCount, long totalCount) {
}
```

In `NotificationRepository.java`:
- `findInboxPage`: native SQL matching `proms.notifications` columns, filtering `recipient_id = :recipientId AND archived_at IS NULL`, optional `:type`, `:unreadOnly`, `:snoozed` (`CASE WHEN :snoozed THEN n.snoozed_until > :now ELSE (n.snoozed_until IS NULL OR n.snoozed_until <= :now) END`), `:q` (`n.payload->>'text' ILIKE '%' || :q || '%'`), `:fromAt` / `:toAt`, optional keyset cursor `(:hasCursor = false OR (n.created_at, n.id) < (:cursorCreatedAt, :cursorId))`, `ORDER BY n.created_at DESC, n.id DESC LIMIT :limitPlusOne`.
- `countActiveByRecipientGroupedByType`: Level 2 JPQL `SELECT new com.hyperdata.proms.module.collaboration.notification.dto.NotificationTypeCountDto(n.type, SUM(CASE WHEN n.readAt IS NULL THEN 1L ELSE 0L END), COUNT(n.id)) FROM Notification n WHERE n.recipientId = :recipientId AND n.archivedAt IS NULL GROUP BY n.type`.
- `countSnoozedByRecipient`: Level 2 JPQL `SELECT COUNT(n.id) FROM Notification n WHERE n.recipientId = :recipientId AND n.archivedAt IS NULL AND n.snoozedUntil > :now`.
- `markAllAsReadByRecipient`: `@Modifying @Query("UPDATE Notification n SET n.readAt = :now WHERE n.recipientId = :recipientId AND n.readAt IS NULL AND n.archivedAt IS NULL")`.

- [ ] **Step 3: Compile & run ArchitectureTest to verify entity and repository rules**

Run: `rtk ./mvnw test-compile test -Dtest="*ArchitectureTest*"`
Expected: PASS (no `@Data`, UUIDv7 compliant, no `Object[]` in repository, no forbidden derived names).

---

### Task 4: DTOs, YAVI Validators & MapStruct Mapper

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/dto/InboxFilterRequest.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/dto/UpdateNotificationRequest.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/dto/DecideNotificationRequest.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/dto/NotificationActorDto.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/dto/NotificationBoardDto.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/dto/NotificationTaskDto.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/dto/NotificationApprovalDto.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/dto/NotificationItemResponse.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/dto/InboxMetaResponse.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/dto/InboxPageResult.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/dto/ReadAllNotificationsResponse.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/dto/QuietHoursDto.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/dto/NotificationSettingsResponse.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/dto/UpdateNotificationSettingsRequest.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/mapper/NotificationMapper.java`
- Test: `src/test/java/com/hyperdata/proms/module/collaboration/notification/dto/NotificationDtoValidationTest.java`

**Interfaces:**
- Produces: Immutable Java 21 `record` DTOs with `@Schema` annotations, YAVI `Validator<T>` instances, and `NotificationMapper`.

- [ ] **Step 1: Write failing validation tests in `NotificationDtoValidationTest`**

Test:
- `InboxFilterRequest.validator`: rejects invalid `type`, `limit < 1` or `limit > 100`, and `from > to`.
- `UpdateNotificationRequest.validator`: rejects `{read: null, archived: null, snoozedUntil: null}` (all omitted), accepts `{read: null, archived: null, snoozedUntil: Optional.empty()}` (explicit `"snoozedUntil": null` cancel snooze).
- `DecideNotificationRequest.validator`: rejects invalid `decision` (`"maybe"`), rejects `rejected` with blank `reason`, accepts `approved` with `reason == null`.
- `UpdateNotificationSettingsRequest.validator`: rejects empty body, rejects invalid `quietHours.from` (`"25:99"`), accepts valid `HH:mm`.

- [ ] **Step 2: Run test to verify it fails**

Run: `rtk ./mvnw test -Dtest="NotificationDtoValidationTest"`
Expected: FAIL (DTO classes do not exist).

- [ ] **Step 3: Implement all DTO records, YAVI validators, and `NotificationMapper`**

Key details:
- `NotificationActorDto(UUID id, String fullName)` — **never include `email`**.
- `NotificationBoardDto(UUID id, String key, String name)`
- `NotificationTaskDto(UUID id, String key, String title)`
- `NotificationApprovalDto(String entityType, UUID entityId, boolean canDecide, String decision, String decisionReason)`
- `NotificationItemResponse(UUID id, String type, NotificationActorDto actor, NotificationBoardDto board, NotificationTaskDto task, String text, String snippet, int groupCount, boolean read, Instant snoozedUntil, NotificationApprovalDto approval, Instant createdAt)`
- `InboxMetaResponse(String nextCursor, long unreadCount, long snoozedCount, Map<String, Long> typeCounts)`
- `NotificationSettingsResponse(boolean sound, boolean desktop, Map<String, Boolean> types, QuietHoursDto quietHours, boolean muteWeekends, @VersionEpochSchema Instant version)`
- `NotificationMapper`: `@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)` with `@Mapping` helpers for assembling `NotificationItemResponse` from `Notification` + enriched `actor`, `board`, `task`, `text`, `snippet`, `groupCount`, `approval`.

- [ ] **Step 4: Run test to verify it passes**

Run: `rtk ./mvnw test -Dtest="NotificationDtoValidationTest"`
Expected: PASS

---

### Task 5: `NotificationClient` & `InboxService` (`API-05`–`API-08`)

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/client/dto/NotificationUnreadSummaryDto.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/client/contract/NotificationClient.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/client/impl/NotificationClientImpl.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/service/InboxService.java`
- Test: `src/test/java/com/hyperdata/proms/module/collaboration/notification/service/InboxServiceTest.java`

**Interfaces:**
- Consumes: `NotificationRepository`, `UserClient`, `BoardClient`, `TaskClient`, `TenantClient`, `NotificationMapper`, `ObjectMapper`, `StringRedisTemplate` (optional/fail-open idempotency cache for `API-08`)
- Produces:
  - `InboxPageResult listInbox(CurrentUser currentUser, InboxFilterRequest filter)`
  - `NotificationItemResponse updateNotification(UUID notificationId, CurrentUser currentUser, UpdateNotificationRequest request)`
  - `ReadAllNotificationsResponse markAllAsRead(CurrentUser currentUser)`
  - `NotificationItemResponse decideNotification(UUID notificationId, CurrentUser currentUser, String idempotencyKey, DecideNotificationRequest request)`

- [ ] **Step 1: Write failing unit tests in `InboxServiceTest`**

BDD `@DisplayName` test cases covering:
1. `API-05` listing: builds `actor` (without `email`), `board`, `task` via batch `Lookups`, encodes `nextCursor` when `rows.size() > limit`, computes `unreadCount`, `snoozedCount`, `typeCounts`, and resolves tenant timezone for `from`/`to` dates.
2. `API-05` `canDecide` matrix: `expense` (`owner`/`finance` → `true`, `member` → `false`), `timesheet` (`owner` or board `pm` → `true`, board `member` → `false`), `deliverable` (board `admin`/`pm`/`guest` → `true`, `viewer` → `false`).
3. `API-05` invalid cursor → `ValidationException` (`422 VALIDATION`).
4. `API-06` partial update: marks read (`read=true`), marks unread (`read=false`), archives (`archived=true`), sets `snoozedUntil`, clears `snoozedUntil` when `Optional.empty()`, leaves `snoozedUntil` untouched when `null` (omitted), and throws `ResourceNotFoundException` (`NOTIFICATION_NOT_FOUND`) when notification belongs to another user or is missing.
5. `API-07` markAllAsRead: returns `updatedCount` from `markAllAsReadByRecipient`.
6. `API-08` decideNotification:
   - Non-approval notification → `422 BR-NT-INVALID-DECISION`.
   - Already decided → `409 NOTIFICATION_ALREADY_DECIDED`.
   - `rejected` without reason → `422 BR-NT-REASON-REQUIRED`.
   - Unauthorized user → `403 FORBIDDEN`.
   - Valid `approved`/`rejected` → updates only `decision`, `decisionReason`, `readAt` on `Notification` (zero calls to any task mutation method), and replays cached result on duplicate `Idempotency-Key`.

- [ ] **Step 2: Run test to verify it fails**

Run: `rtk ./mvnw test -Dtest="InboxServiceTest"`
Expected: FAIL (`InboxService` does not exist).

- [ ] **Step 3: Implement `NotificationClient`, `NotificationClientImpl`, and `InboxService`**

Key implementation details in `InboxService`:
- `@Service`, `@RequiredArgsConstructor`, `@TenantScoped`.
- `listInbox`: `@Transactional(readOnly = true)`:
  - Validate `filter` via `YaviValidator.validateAndThrow(InboxFilterRequest.validator, filter)`.
  - Resolve `ZoneId` from `tenantClient.getTenantDetail(tenantId)` (fallback `ZoneOffset.UTC`).
  - Decode Base64URL cursor (`"epochMicros|uuid"` or `"iso|uuid"`).
  - Fetch `limit + 1` rows via `notificationRepository.findInboxPage(...)`.
  - Use `Lookups.extractIds` for `actorId`, `boardId`, `taskId`, then single batch call each to `userClient.findSummariesByIds`, `boardClient.findByIds`, `taskClient.findRefsByIds`, and `boardClient.getPermissions(approvalBoardIds, userId)` via `Lookups.toMap`.
  - Parse `payload` JSON safely (`text`, `snippet`, `groupCount`, fallback defaults if missing).
- `decideNotification`: `@Transactional`:
  - Check idempotency key in Redis (`notif-decision:<tenantId>:<userId>:<key>`, 24h TTL) fail-open if Redis unavailable; validate length 8..128 if provided.
  - Validate decision (`BR-NT-INVALID-DECISION`) and rejection reason (`BR-NT-REASON-REQUIRED`) using `ValidationException(code, Messages.get(...), null, List.of(...))`.
  - Verify `NotificationType.APPROVAL.equals(notification.getType())` (`422 BR-NT-INVALID-DECISION`), `notification.getDecision() == null` (`409 NOTIFICATION_ALREADY_DECIDED`), and `canDecide(...)` (`403 CommonErrorCode.FORBIDDEN`).
  - Update `decision`, `decisionReason`, and `readAt` (if null) on `Notification`, save, enrich & return.

- [ ] **Step 4: Run test to verify it passes**

Run: `rtk ./mvnw test -Dtest="InboxServiceTest"`
Expected: PASS

---

### Task 6: `NotificationSettingsService` (`API-30`, `API-31`, `API-71`)

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/service/NotificationSettingsService.java`
- Test: `src/test/java/com/hyperdata/proms/module/collaboration/notification/service/NotificationSettingsServiceTest.java`

**Interfaces:**
- Consumes: `UserPreferenceRepository`, `NotificationOutboxRepository`, `RateLimitService`, `ObjectMapper`
- Produces:
  - `NotificationSettingsResponse getSettings(CurrentUser currentUser)`
  - `NotificationSettingsResponse updateSettings(CurrentUser currentUser, UpdateNotificationSettingsRequest request)`
  - `void sendTestNotification(CurrentUser currentUser)`

- [ ] **Step 1: Write failing unit tests in `NotificationSettingsServiceTest`**

BDD `@DisplayName` test cases:
1. `API-30` when no `UserPreference` row exists → returns default `NotificationSettingsResponse` (`sound=true`, `desktop=true`, default `types`, `quietHours={false,"22:00","07:00"}`, `muteWeekends=false`, `version=null`).
2. `API-30` when `UserPreference` row exists → merges stored JSON over defaults and returns `version = pref.getUpdatedAt()`.
3. `API-31` when row exists and `If-Match` matches → merges partial update (`sound`, `types`, `quietHours`, `muteWeekends`) and returns updated settings with refreshed `version`.
4. `API-31` when row exists and `If-Match` mismatches → throws `StaleVersionException` (`409 STALE_VERSION` with `current` snapshot); when `If-Match` missing → throws `IfMatchRequiredException` (`428`).
5. `API-31` when no row exists yet → creates `UserPreference` row with merged settings.
6. `API-71` when `RateLimitService.tryAcquire` allows → saves `NotificationOutboxEvent` (`eventType = NotificationTestRequested`, `aggregateId = userId`, `payload = "{}"`).
7. `API-71` when `RateLimitService.tryAcquire` rejects → throws `BusinessException` with `HttpStatus.TOO_MANY_REQUESTS` and `CommonErrorCode.RATE_LIMIT_EXCEEDED`, without saving outbox row.

- [ ] **Step 2: Run test to verify it fails**

Run: `rtk ./mvnw test -Dtest="NotificationSettingsServiceTest"`
Expected: FAIL (`NotificationSettingsService` does not exist).

- [ ] **Step 3: Implement `NotificationSettingsService`**

Key implementation details:
- `@Service`, `@RequiredArgsConstructor`, `@TenantScoped`.
- `getSettings`: `@Transactional(readOnly = true)`.
- `updateSettings`: `@Transactional`:
  - Validate with `YaviValidator.validateAndThrow(UpdateNotificationSettingsRequest.validator, request)`.
  - If `UserPreference` exists: call `ConcurrencyGuard.requireMatch(existing.getUpdatedAt(), () -> toResponse(existing))`.
  - Deep-merge `types` map and `quietHours` into existing JSON, `saveAndFlush(pref)` so `updatedAt` trigger value is reloaded into `pref.getUpdatedAt()`.
- `sendTestNotification`: `@Transactional`:
  - `RateLimitResult result = rateLimitService.tryAcquire(new RateLimitTarget(NotificationLimits.TEST_RATE_LIMIT_PREFIX + tenantId + ":" + userId, NotificationLimits.TEST_RATE_LIMIT_CAPACITY, NotificationLimits.TEST_RATE_LIMIT_CAPACITY, Duration.ofMinutes(NotificationLimits.TEST_RATE_LIMIT_REFILL_MINUTES), 0));`
  - If `!result.allowed()`, throw `new BusinessException(CommonErrorCode.RATE_LIMIT_EXCEEDED, Messages.get("notification.test.rate_limited"), HttpStatus.TOO_MANY_REQUESTS)`.
  - Persist `NotificationOutboxEvent` with `NotificationOutboxEventType.NOTIFICATION_TEST_REQUESTED`.

- [ ] **Step 4: Run test to verify it passes**

Run: `rtk ./mvnw test -Dtest="NotificationSettingsServiceTest"`
Expected: PASS

---

### Task 7: REST Controllers, OpenAPI Contracts, Controller Tests & Quality Gates

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/controller/InboxApi.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/controller/InboxController.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/controller/NotificationSettingsApi.java`
- Create: `src/main/java/com/hyperdata/proms/module/collaboration/notification/controller/NotificationSettingsController.java`
- Test: `src/test/java/com/hyperdata/proms/module/collaboration/notification/controller/InboxControllerTest.java`
- Test: `src/test/java/com/hyperdata/proms/module/collaboration/notification/controller/NotificationSettingsControllerTest.java`

**Interfaces:**
- Consumes: `InboxService`, `NotificationSettingsService`, `SecurityContextHelper`, `Messages`, `RestResponse`
- Produces:
  - `GET /api/v1/inbox` (`API-05`)
  - `PATCH /api/v1/inbox/{notificationId}` (`API-06`)
  - `POST /api/v1/inbox/read-all` (`API-07`)
  - `POST /api/v1/inbox/{notificationId}/decision` (`API-08`)
  - `GET /api/v1/me/notification-settings` (`API-30`)
  - `PATCH /api/v1/me/notification-settings` (`API-31`, annotated `@ApiConcurrencyControl`)
  - `POST /api/v1/me/notification-settings/test` (`API-71`)

- [ ] **Step 1: Write failing controller tests (`InboxControllerTest` & `NotificationSettingsControllerTest`)**

Use `MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler()).setMessageConverters(new MappingJackson2HttpMessageConverter(new ObjectMapper().findAndRegisterModules())).build()` and set `CurrentUser` in `SecurityContextHolder`:
- Verify `GET /api/v1/inbox` returns `200`, `data[]`, and `meta.unreadCount`, `meta.snoozedCount`, `meta.typeCounts`, `meta.nextCursor`.
- Verify `PATCH /api/v1/inbox/{id}` passes `snoozedUntil: Optional.empty()` when JSON contains `"snoozedUntil": null`, and returns `404` when `ResourceNotFoundException` is thrown.
- Verify `POST /api/v1/inbox/read-all` returns `200` with `data.updatedCount`.
- Verify `POST /api/v1/inbox/{id}/decision` returns `200` on approval and `422` (`error.code = BR-NT-REASON-REQUIRED`) when rejected without reason.
- Verify `GET /api/v1/me/notification-settings` returns `200` with settings.
- Verify `PATCH /api/v1/me/notification-settings` returns `200` and propagates `409 STALE_VERSION`.
- Verify `POST /api/v1/me/notification-settings/test` returns `200` (`data: null`) and `429 RATE_LIMIT_EXCEEDED` on rate limit.

- [ ] **Step 2: Run controller tests to verify they fail**

Run: `rtk ./mvnw test -Dtest="InboxControllerTest,NotificationSettingsControllerTest"`
Expected: FAIL (controllers do not exist).

- [ ] **Step 3: Implement `InboxApi`, `InboxController`, `NotificationSettingsApi`, `NotificationSettingsController`**

Ensure:
- All HTTP mappings & OpenAPI annotations (`@Tag`, `@Operation`, `@ApiResponses`, `@Parameter`, `@ApiResponseNotFound`, `@ApiConcurrencyControl`) live on `*Api.java` interfaces only.
- Controllers only have `@RestController` + `@RequiredArgsConstructor`, call `SecurityContextHelper.getRequiredCurrentUser()`, delegate to services, and wrap responses in `RestResponse.ok(...)` with `Messages.get(...)`.
- No `@Transactional` on controllers, no repository injection in controllers.

- [ ] **Step 4: Run formatting, targeted tests, and `ArchitectureTest`**

Run:
```bash
rtk ./mvnw spotless:apply
rtk ./mvnw test -Dtest="com.hyperdata.proms.module.collaboration.notification.**.*Test,com.hyperdata.proms.module.work.client.*Test,*ArchitectureTest*"
```
Expected: All tests PASS and Spotless formatting is clean.

---

## Self-Review Checklist
- **Spec coverage**: Every endpoint (`API-05`–`API-08`, `API-30`, `API-31`, `API-71`), Golden Stack batch lookup (`BoardClient`, `TaskClient`, `UserClient`, `TenantClient`), `API-08` notification-only scope, `API-06` no-`If-Match`, `API-30`/`API-31` `.docx` v1.1 schema, and `API-71` 1x/min rate limit maps directly to Tasks 1–7.
- **No placeholders**: Exact file paths, package names, constants, methods, and `./mvnw` commands provided throughout.
- **Type consistency**: `TaskRefDto`, `BoardClient.findByIds`, `BoardClient.getPermissions`, `NotificationItemResponse`, `InboxPageResult`, `NotificationSettingsResponse`, and `UpdateNotificationRequest` (`Optional<Instant> snoozedUntil`) match across all tasks.
