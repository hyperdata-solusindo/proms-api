# Design Spec: Chat Media Upload (`#11`)

## 1. Overview
Implement `POST /api/v1/chat/upload` (`API-41`) to allow authenticated users to upload images and documents securely within the chat module, using the existing `proms.attachments` table (with PostgreSQL RLS) and a driver-based storage abstraction (`STORAGE_DRIVER=local` via `.env`).

## 2. Architecture & Storage (`common/storage/`)
- **`StorageProperties`** (`@ConfigurationProperties(prefix = "app.storage")`):
  - `driver`: `STORAGE_DRIVER` (default: `local`)
  - `localPath`: `STORAGE_LOCAL_PATH` (default: `./uploads`)
  - `maxSizeBytes`: `STORAGE_MAX_SIZE_BYTES` (default: `26214400` / 25 MB)
  - `allowedMimeTypes`: default list of safe image & document MIME types (`image/jpeg`, `image/png`, `image/webp`, `image/gif`, `application/pdf`, `application/msword`, `application/vnd.openxmlformats-officedocument.wordprocessingml.document`, `application/vnd.ms-excel`, `application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`, `text/plain`).
- **`StorageService`** (interface):
  - `String store(UUID tenantId, String originalFilename, String mimeType, InputStream content, long sizeBytes)` -> returns `storageKey` (`{tenantId}/chat/{yyyy}/{MM}/{uuid}.{ext}`).
  - `void delete(String storageKey)`
- **`LocalStorageService`**:
  - `@ConditionalOnProperty(name = "app.storage.driver", havingValue = "local", matchIfMissing = true)`
  - Stores files under `{localPath}/{storageKey}` with path traversal protection.

## 3. Domain Module (`com.hyperdata.proms.module.chat.media`)
- **`entity/Attachment.java`**: Maps to `proms.attachments` using `@Getter`, `@Setter`, `@NoArgsConstructor`, `@AllArgsConstructor(access = AccessLevel.PROTECTED)`, `@UuidGenerator(style = UuidGenerator.Style.VERSION_7)`, `@PrePersist`.
- **`repository/AttachmentRepository.java`**: `JpaRepository<Attachment, UUID>`.
- **`constant/MediaConstants.java`**: Centralized constants for message keys, path prefixes, and error codes (Zero Magic Strings).
- **`dto/MediaUploadResponse.java`**: Java 21 `record` with OpenAPI `@Schema`.
- **`service/ChatMediaService.java`**: Validates file (non-empty, size `<= maxSizeBytes`, allowed MIME type), stores via `StorageService`, persists `Attachment` (with RLS `tenant_id`), and rolls back stored file if DB persistence fails.
- **`controller/ChatMediaController.java`**: `POST /api/v1/chat/upload` (`multipart/form-data`), returns HTTP `201 Created` with `RestResponse<MediaUploadResponse>`.

## 4. Verification
- Unit tests (`ChatMediaServiceTest`) & Controller tests (`ChatMediaControllerTest` with `standaloneSetup`) using BDD `@DisplayName`.
- `./mvnw spotless:check` and `./mvnw test -Dtest="*ArchitectureTest*"`.
