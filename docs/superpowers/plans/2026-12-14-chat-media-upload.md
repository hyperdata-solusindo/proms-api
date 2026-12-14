# Chat Media Upload Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Implement `POST /api/v1/chat/upload` (`API-41`) for tenant-isolated file & media uploads backed by `proms.attachments` and a `.env`-driven `StorageService` (`STORAGE_DRIVER=local`).

**Architecture:** Add a shared `StorageService` abstraction + `LocalStorageService` in `common/storage/` configured via `StorageProperties` (`@ConfigurationProperties(prefix = "app.storage")`). Implement the `com.hyperdata.proms.module.chat.media` feature with `Attachment` entity (mapped to `proms.attachments`), `AttachmentRepository`, `ChatMediaService`, and `ChatMediaController`.

**Tech Stack:** Java 21, Spring Boot 4.1.x, Spring Data JPA, PostgreSQL 16 (RLS), YAVI, OpenAPI/Scalar, JUnit 5 + Mockito.

**Spec:** [`docs/superpowers/specs/2026-12-14-chat-media-upload-design.md`](file:///home/kholifan/Projects/Java/proms-api/docs/superpowers/specs/2026-12-14-chat-media-upload-design.md)

## Global Constraints
- **2-Layer Modular Monolith**: Place shared storage in `common/storage/` and chat media in `module.chat.media`.
- **No Entity Leakage**: Controllers and Clients return Java 21 `record` DTOs, never `@Entity`.
- **Entities**: Use `@Getter`, `@Setter`, `@NoArgsConstructor`, `@AllArgsConstructor(access = AccessLevel.PROTECTED)`, `@UuidGenerator(style = UuidGenerator.Style.VERSION_7)`, and `@PrePersist`.
- **Zero Magic Strings & i18n**: Centralize constants in `MediaConstants` and resolve user-facing messages via `Messages.get(...)`.
- **Security**: Enforce tenant-isolated storage paths, path traversal protection, MIME & size validation (max 25 MB / `26214400` bytes), and zero credential/path leakage in logs.

---

### Task 1: Storage Abstraction & Local Driver (`common/storage/`)

**Files:**
- Create: `src/main/java/com/hyperdata/proms/common/storage/StorageProperties.java`
- Create: `src/main/java/com/hyperdata/proms/common/storage/StorageService.java`
- Create: `src/main/java/com/hyperdata/proms/common/storage/LocalStorageService.java`
- Modify: `src/main/resources/application.yaml` (add `app.storage` defaults mapped to `STORAGE_DRIVER`, `STORAGE_LOCAL_PATH`, `STORAGE_MAX_SIZE_BYTES`)
- Test: `src/test/java/com/hyperdata/proms/common/storage/LocalStorageServiceTest.java`

- [ ] **Step 1: Write the failing test** (`LocalStorageServiceTest` with `@TempDir`, testing `store(...)` creates file under `{tenantId}/chat/{yyyy}/{MM}/{uuid}.{ext}`, rejects path traversal, and `delete(...)` removes it).
- [ ] **Step 2: Run test to verify it fails** (`./mvnw test -Dtest="com.hyperdata.proms.common.storage.LocalStorageServiceTest"`).
- [ ] **Step 3: Implement `StorageProperties`, `StorageService`, `LocalStorageService`, and `application.yaml` config**.
- [ ] **Step 4: Run test to verify it passes**.

---

### Task 2: `Attachment` Entity, `AttachmentRepository` & `MediaConstants`

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/chat/media/constant/MediaConstants.java`
- Create: `src/main/java/com/hyperdata/proms/module/chat/media/entity/Attachment.java`
- Create: `src/main/java/com/hyperdata/proms/module/chat/media/repository/AttachmentRepository.java`
- Modify: `src/main/resources/messages/messages.properties` (and `messages_id.properties` if present) for upload error keys.

- [ ] **Step 1: Create `MediaConstants`** with message keys, path prefix, and error codes.
- [ ] **Step 2: Create `Attachment` entity** mapped to `proms.attachments` with UUIDv7 and `@PrePersist`.
- [ ] **Step 3: Create `AttachmentRepository`** extending `JpaRepository<Attachment, UUID>`.
- [ ] **Step 4: Add localized message keys** to `messages.properties`.

---

### Task 3: `ChatMediaService` & `MediaUploadResponse`

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/chat/media/dto/MediaUploadResponse.java`
- Create: `src/main/java/com/hyperdata/proms/module/chat/media/service/ChatMediaService.java`
- Test: `src/test/java/com/hyperdata/proms/module/chat/media/service/ChatMediaServiceTest.java`

- [ ] **Step 1: Write the failing test** (`ChatMediaServiceTest` with BDD `@DisplayName`: successful upload, empty file rejected, disallowed MIME type rejected, oversized file > 25 MB rejected, physical file deleted if DB save fails).
- [ ] **Step 2: Run test to verify it fails** (`./mvnw test -Dtest="com.hyperdata.proms.module.chat.media.service.ChatMediaServiceTest"`).
- [ ] **Step 3: Implement `MediaUploadResponse` record and `ChatMediaService`**.
- [ ] **Step 4: Run test to verify it passes**.

---

### Task 4: `ChatMediaController` (`POST /api/v1/chat/upload`) & Verification

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/chat/media/controller/ChatMediaController.java`
- Test: `src/test/java/com/hyperdata/proms/module/chat/media/controller/ChatMediaControllerTest.java`

- [ ] **Step 1: Write the failing test** (`ChatMediaControllerTest` using `MockMvcBuilders.standaloneSetup`, BDD `@DisplayName`, verifying HTTP `201` + `RestResponse<MediaUploadResponse>`).
- [ ] **Step 2: Run test to verify it fails** (`./mvnw test -Dtest="com.hyperdata.proms.module.chat.media.controller.ChatMediaControllerTest"`).
- [ ] **Step 3: Implement `ChatMediaController`** with OpenAPI `@Tag`, `@Operation`, `@ApiResponses`.
- [ ] **Step 4: Run targeted tests, Spotless, and ArchitectureTest**:
  - `./mvnw test -Dtest="com.hyperdata.proms.module.chat.media.*Test"`
  - `./mvnw spotless:apply && ./mvnw spotless:check`
  - `./mvnw test -Dtest="*ArchitectureTest*"`
