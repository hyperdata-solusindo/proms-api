# Task Comments & Attachments Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Implement Task Comments (`API-20`, `API-21`) and Task Attachments (`API-24`, `API-25`, `API-26`, `API-69`) in `com.hyperdata.proms.module.work.task` using existing Liquibase tables `proms.comments` and `proms.attachments`.

**Architecture:** Follow the 2-layer modular monolith in `AGENTS.md`: JPA entities with UUIDv7 (`@UuidGenerator(style = UuidGenerator.Style.VERSION_7)`), Level 2 `@Query` JPQL repositories, Java 21 `record` DTOs with YAVI validation, MapStruct mappers, Golden Stack `Lookups` + `UserClient` for author/uploader enrichment, and HTTP 404 IDOR defense.

**Tech Stack:** Java 21, Spring Boot 4.1.x, Spring Data JPA, PostgreSQL 16 (RLS), YAVI, MapStruct, JUnit 5 + Mockito.

**Spec:** GitHub Issue #26 (`[Work:Task] Implement Task Comments & Attachments`) & `Kontrak-API-Mobile-PROMS-v1.1-per-layar.docx`

## Global Constraints

- Zero new Liquibase migrations: map directly to `proms.comments` and `proms.attachments` in `04-proms-tables.sql`.
- All DTOs must be Java 21 `record`; no JPA `@Entity` returned from controllers or clients.
- Entities use `@Getter`, `@Setter`, `@NoArgsConstructor`, `@AllArgsConstructor(access = AccessLevel.PROTECTED)` (NO `@Data`).
- Zero Magic Strings: use constants in `constant/` (e.g., `TaskCommentVisibility`) and `Messages.get(...)`.
- Cross-tenant / missing resource queries must return HTTP 404 (IDOR defense).
- Targeted inner-loop testing: `./mvnw test -Dtest="com.hyperdata.proms.module.work.task.*Test"`.

---

### Task 1: Task Comments (`API-20`, `API-21`)

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/work/task/constant/TaskCommentVisibility.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/task/entity/TaskComment.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/task/repository/TaskCommentRepository.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/task/dto/CreateTaskCommentRequest.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/task/dto/TaskCommentResponse.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/task/service/TaskCommentService.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/task/controller/TaskApi.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/task/controller/TaskController.java`
- Test: `src/test/java/com/hyperdata/proms/module/work/task/service/TaskCommentServiceTest.java`

- [ ] **Step 1: Write failing unit tests for `TaskCommentServiceTest`**
  - Cover: `GET /tasks/{taskId}/comments` returns enriched comments (author via `UserClient`), `GET` throws 404 when task not found/cross-tenant, `POST` creates comment and returns 201, `POST` throws 422 on blank bodyText.
- [ ] **Step 2: Run test to verify it fails**
  - Run: `rtk ./mvnw test -Dtest="TaskCommentServiceTest"`
  - Expected: Compilation failure (classes not yet created).
- [ ] **Step 3: Create `TaskCommentVisibility`, `TaskComment` entity, and `TaskCommentRepository`**
  - Map `TaskComment` to `proms.comments` (`id`, `tenantId`, `taskId`, `authorId`, `body` jsonb, `bodyText`, `visibility`, `editedAt`, `createdAt`, `updatedAt`, `deletedAt`, `deletedBy`).
  - Add Level 2 `@Query` JPQL `findActiveByTaskId(UUID taskId)` ordered by `createdAt ASC`.
- [ ] **Step 4: Create `CreateTaskCommentRequest` (with YAVI validator) and `TaskCommentResponse` records**
- [ ] **Step 5: Implement `TaskCommentService` and wire `GET`/`POST /tasks/{taskId}/comments` in `TaskApi` & `TaskController`**
- [ ] **Step 6: Run `TaskCommentServiceTest` and verify it passes**
  - Run: `rtk ./mvnw test -Dtest="TaskCommentServiceTest"`

---

### Task 2: Task Attachments (`API-24`, `API-25`, `API-26`, `API-69`)

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/work/task/entity/TaskAttachment.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/task/repository/TaskAttachmentRepository.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/task/dto/TaskAttachmentResponse.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/task/service/TaskAttachmentService.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/task/controller/TaskApi.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/task/controller/TaskController.java`
- Test: `src/test/java/com/hyperdata/proms/module/work/task/service/TaskAttachmentServiceTest.java`

- [ ] **Step 1: Write failing unit tests for `TaskAttachmentServiceTest`**
  - Cover: list attachments (`API-24`), upload attachment ≤ 25 MB (`API-25`), reject > 25 MB (`422`), download attachment (`API-26`), soft-delete attachment (`API-69`), and 404 IDOR checks.
- [ ] **Step 2: Run test to verify it fails**
  - Run: `rtk ./mvnw test -Dtest="TaskAttachmentServiceTest"`
- [ ] **Step 3: Create `TaskAttachment` entity (mapped to `proms.attachments`) and `TaskAttachmentRepository`**
- [ ] **Step 4: Create `TaskAttachmentResponse` record and `TaskAttachmentService` (reusing storage pattern from `ChatMediaController`)**
- [ ] **Step 5: Wire `API-24`, `API-25`, `API-26`, `API-69` in `TaskApi` & `TaskController` with OpenAPI annotations**
- [ ] **Step 6: Run `TaskAttachmentServiceTest` and verify it passes**
  - Run: `rtk ./mvnw test -Dtest="TaskAttachmentServiceTest"`

---

### Task 3: Verification & Definition of Done

- [ ] **Step 1: Run all task module tests**
  - Run: `rtk ./mvnw test -Dtest="com.hyperdata.proms.module.work.task.*Test"`
- [ ] **Step 2: Format code with Spotless**
  - Run: `rtk ./mvnw spotless:apply`
- [ ] **Step 3: Run ArchitectureTest**
  - Run: `rtk ./mvnw test -Dtest="*ArchitectureTest*"`
- [ ] **Step 4: Run full verification**
  - Run: `rtk ./mvnw clean verify`
