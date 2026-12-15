# Design Spec: Lampiran Task (`work.attachment` — `API-24`, `API-25`, `API-26`, `API-69`)

**Date**: 2026-12-15
**Status**: Approved Design (Pending Spec Review)
**Sub-project**: 3 of 3 (`work.attachment`, setelah Sub-proyek 1 path alignment dan Sub-proyek 2 `work.comment`)
**Sources**:
- Google Drive: `Kontrak-API-Mobile-PROMS-v1.1-per-layar.docx` (v1.1, 2026-11-23)
- Repository mapping: [`docs/mobile-v1-api-mapping-spring.md`](../../mobile-v1-api-mapping-spring.md)
- Master directives: [`AGENTS.md`](../../../AGENTS.md) & [`docs/rules/`](../../rules/)
- Database baseline: [`04-proms-tables.sql`](../../../src/main/resources/db/changelog/changes/04-proms-tables.sql) (`proms.attachments`)

---

## 1. Overview & Locked Decisions

Mengimplementasikan manajemen lampiran task pada paket `com.hyperdata.proms.module.work.attachment`, memperluas infrastruktur penyimpanan bersama `com.hyperdata.proms.common.storage`, serta mengisi daftar `attachments` pada `TaskDetailResponse` di `TaskService#buildDetail`:

| API ID | Method & Path | Modul | Deskripsi |
|---|---|---|---|
| `API-24` | `GET /api/v1/tasks/{taskId}/attachments` | `work.attachment` | Daftar lampiran aktif milik task urut terbaru dulu |
| `API-25` | `POST /api/v1/tasks/{taskId}/attachments` | `work.attachment` | Unggah lampiran (`multipart/form-data`, maks 25 MB) ke task |
| `API-26` | `GET /api/v1/attachments/{attachmentId}/download` | `work.attachment` | Mendapatkan URL unduh sementara (TTL 5 menit) dalam JSON envelope |
| `API-69` | `DELETE /api/v1/attachments/{attachmentId}` | `work.attachment` | Soft-delete lampiran & hapus file fisik setelah transaksi commit |
| *(Internal)* | `GET /api/v1/attachments/content` (`@Hidden`) | `work.attachment` | Endpoint streaming lokal bertanda tangan HMAC-SHA256 untuk URL dari `API-26` mode `local` |

### Locked Design Decisions
1. **Modul `work.attachment` Mandiri (Tanpa Menyentuh `chat.media`)**:
   - `work.attachment` mendefinisikan entitas `TaskAttachment` yang memetakan `proms.attachments` untuk menjaga isolasi batas domain (`ArchitectureTest`).
2. **Upload `multipart/form-data` Tanpa Migrasi DB**:
   - Mengikuti skema `proms.attachments` (`size_bytes > 0 AND size_bytes <= 26214400`, `storage_key NOT NULL`, `mime_type NOT NULL`); alternatif tautan eksternal (`application/json`) tidak masuk scope tanpa kolom DB baru.
3. **Signed Local Download URL (`common.storage` + `SecurityConfig`)**:
   - `StorageService` diperluas dengan `store(tenantId, scopeFolder, ...)`, `generateDownloadUrl(...)`, dan `openStream(...)`.
   - Pada `LocalStorageService`, URL unduh mengarah ke `GET /api/v1/attachments/content?key=...&name=...&mime=...&expires=...&sig=...` bertanda tangan HMAC-SHA256 (`MessageDigest.isEqual`), TTL 5 menit, di-`permitAll()` di `SecurityConfig`.
   - `LocalStorageService` mengelola kunci signing secara lazy: memakai `app.storage.signing-secret` (`STORAGE_SIGNING_SECRET`) jika dikonfigurasi, atau menghasilkan kunci ephemeral `SecureRandom` per instance bila kosong (nol hardcoded credentials, dan aman dipanggil dari unit test tanpa `@PostConstruct`).
4. **Concurrency `API-69`**:
   - Tabel `proms.attachments` tidak memiliki kolom `updated_at`. Header `If-Match` pada `DELETE /api/v1/attachments/{attachmentId}` bersifat **opsional**: jika dikirim, dicocokkan dengan `attachment.getCreatedAt()`; jika tidak dikirim, request tetap diproses.

---

## 2. Architecture & Package Layout

```text
com.hyperdata.proms/
├── common/
│   ├── security/
│   │   └── SecurityConfig.java               # PermitAll GET /api/v1/attachments/content
│   └── storage/
│       ├── StorageDownloadUrl.java           # [BARU] record(String url, Instant expiresAt)
│       ├── StorageProperties.java            # Tambah publicBaseUrl="", signingSecret="", downloadTtlSeconds=300
│       ├── StorageService.java               # Tambah store(..., scopeFolder), generateDownloadUrl, openStream, verifyDownloadSignature
│       └── LocalStorageService.java          # Implementasi HMAC-SHA256 signing/verification & InputStream reader
└── module/work/
    ├── attachment/
    │   ├── constant/
    │   │   ├── AttachmentErrorCode.java      # ATTACHMENT_NOT_FOUND, FORBIDDEN_ATTACHMENT_UPLOAD, BR_TS_05
    │   │   └── AttachmentLimits.java         # MAX_SIZE_BYTES=26214400L, DOWNLOAD_TTL_SECONDS=300L, BLOCKED_EXTENSIONS
    │   ├── controller/
    │   │   ├── AttachmentApi.java            # @Tag(name = "Tasks"), endpoints API-24, 25, 26, 69 + @Hidden content stream
    │   │   └── AttachmentController.java     # @RestController implements AttachmentApi
    │   ├── dto/
    │   │   ├── AttachmentDownloadResponse.java # record(String url, Instant expiresAt)
    │   │   └── AttachmentItemResponse.java   # record(UUID id, String fileName, String mimeType, long sizeBytes, String downloadUrl, TaskUserDto uploadedBy, Instant createdAt)
    │   ├── entity/
    │   │   └── TaskAttachment.java           # proms.attachments (@UuidGenerator VERSION_7)
    │   ├── event/
    │   │   ├── AttachmentDeletedEvent.java   # record(String storageKey)
    │   │   └── AttachmentCleanupListener.java # @TransactionalEventListener(phase = AFTER_COMMIT)
    │   ├── mapper/
    │   │   └── AttachmentMapper.java         # MapStruct (SPRING, IGNORE)
    │   ├── repository/
    │   │   └── TaskAttachmentRepository.java # Level 2 @Query (findActiveByTaskId, findActiveTaskAttachmentById)
    │   └── service/
    │       └── AttachmentService.java        # API-24, 25, 26, 69 + content stream verification
    └── task/
        ├── constant/
        │   └── TaskActivityAction.java       # Tambah ATTACHMENT_ADDED = "attachment_added", ATTACHMENT_REMOVED = "attachment_removed"
        └── service/
            └── TaskService.java              # Isi TaskDetailResponse.attachments di buildDetail()
```

---

## 3. Data Model, Storage Contract & Repository Rules

### 3.1 `StorageService` & `LocalStorageService`
1. `default String store(UUID tenantId, String originalFilename, String mimeType, InputStream content, long sizeBytes)` tetap tersedia (memanggil `store(tenantId, "chat", ...)` agar `ChatMediaService` tidak berubah).
2. `String store(UUID tenantId, String scopeFolder, String originalFilename, String mimeType, InputStream content, long sizeBytes)`: menyusun `storageKey` sebagai `"%s/%s/%04d/%02d/%s%s"` dengan validasi anti path-traversal.
3. `StorageDownloadUrl generateDownloadUrl(String storageKey, String fileName, String mimeType, Duration ttl)`:
   - Hitung `expiresAt = Instant.now().plus(ttl)` (`expiresEpoch = expiresAt.getEpochSecond()`).
   - Hitung signature HMAC-SHA256 atas `storageKey + "|" + fileName + "|" + mimeType + "|" + expiresEpoch` (Base64URL tanpa padding).
   - Kembalikan `StorageDownloadUrl(baseUrl + "/api/v1/attachments/content?key=...&name=...&mime=...&expires=...&sig=...", expiresAt)`.
4. `InputStream openStream(String storageKey, String fileName, String mimeType, long expiresEpoch, String signature)`:
   - Verifikasi `expiresEpoch >= Instant.now().getEpochSecond()` dan HMAC signature cocok secara constant-time (`MessageDigest.isEqual`); jika tidak valid/kedaluwarsa → lempar `BusinessException(CommonErrorCode.FORBIDDEN, ..., HttpStatus.FORBIDDEN)`.
   - Validasi path normalization (`target.startsWith(root)`), periksa file ada (jika tidak → `404 ATTACHMENT_NOT_FOUND`), dan buka `Files.newInputStream(target)`.

### 3.2 `TaskAttachment` (`proms.attachments`) & `TaskAttachmentRepository`
- `@Id @UuidGenerator(style = UuidGenerator.Style.VERSION_7) private UUID id;`
- Field: `tenantId`, `taskId`, `commentId`, `fileName`, `mimeType`, `sizeBytes`, `storageKey`, `uploadedBy`, `createdAt`, `deletedAt`, `deletedBy`.
- Level 2 `@Query` pada `TaskAttachmentRepository`:
  - `findActiveByTaskId(UUID taskId)`: `WHERE a.taskId = :taskId AND a.deletedAt IS NULL ORDER BY a.createdAt DESC`
  - `findActiveTaskAttachmentById(UUID id)`: `WHERE a.id = :id AND a.taskId IS NOT NULL AND a.deletedAt IS NULL`

---

## 4. API & Business Logic Specification

### 4.1 `API-24`: `GET /api/v1/tasks/{taskId}/attachments`
1. Cek `Task` aktif (`404 TASK_NOT_FOUND`) & `BoardClient.getPermission(task.getBoardId(), userId)` (non-member atau `guest` pada `!sharedWithClient` → `404 TASK_NOT_FOUND`).
2. Ambil `List<TaskAttachment>` via `findActiveByTaskId(taskId)`.
3. Enrich `uploadedBy` lewat 1 batch `UserClient.findSummariesByIds(...)` (Golden Stack `Lookups`), dan isi `downloadUrl` lewat `storageService.generateDownloadUrl(...)`.
4. Kembalikan `200 OK` berisi `List<AttachmentItemResponse>`.

### 4.2 `API-25`: `POST /api/v1/tasks/{taskId}/attachments`
- **Headers**: `Authorization`, `X-Tenant`, optional `Idempotency-Key` (`String`).
- **Request**: `MultipartFile file` (`@RequestPart("file")`).
- **Flow**:
  1. Cek `Task` aktif & `BoardClient.getPermission` (`404 TASK_NOT_FOUND`).
  2. Cek status board: `BoardStatus.ARCHIVED` → `409 BOARD_ARCHIVED`.
  3. Cek role: `VIEWER` atau `GUEST` (dan bukan owner) → `403 FORBIDDEN_ATTACHMENT_UPLOAD`.
  4. Validasi file (`422 BR-TS-05` untuk setiap kegagalan di bawah):
     - `file == null || file.isEmpty() || file.getSize() <= 0`
     - `file.getSize() > storageProperties.getMaxSizeBytes()` (25 MB)
     - Ekstensi file berada dalam `AttachmentLimits.BLOCKED_EXTENSIONS` (`.exe`, `.bat`, `.cmd`, `.sh`, `.ps1`, `.msi`, `.dll`, `.vbs`, `.js`, `.jar`, `.php`, `.scr`, `.com`, `.pif`)
     - MIME type ternormalisasi tidak ada dalam `storageProperties.getAllowedMimeTypes()`.
  5. Simpan file ke `storageService.store(tenantId, "tasks", originalFilename, mimeType, stream, sizeBytes)`.
  6. Simpan `TaskAttachment` ke DB; bila penyimpanan DB gagal, rollback dengan memanggil `storageService.delete(storageKey)`.
  7. Catat `TaskActivities` (`action = TaskActivityAction.ATTACHMENT_ADDED`, `field = TaskActivityField.ATTACHMENT`, `newValue = {"value": originalFilename}`).
  8. Kembalikan `201 Created` berisi `AttachmentItemResponse` dengan `downloadUrl` 5 menit dan pesan `Messages.get("attachment.uploaded.success")`.

### 4.3 `API-26`: `GET /api/v1/attachments/{attachmentId}/download` & `@Hidden GET /api/v1/attachments/content`
- **`API-26`**:
  1. Ambil `TaskAttachment` via `findActiveTaskAttachmentById(attachmentId)` (`404 ATTACHMENT_NOT_FOUND`).
  2. Ambil `Task` induk aktif dan cek `BoardClient.getPermission` (non-member atau `guest` pada `!sharedWithClient` → `404 ATTACHMENT_NOT_FOUND`).
  3. Generate `StorageDownloadUrl` dengan TTL 5 menit → kembalikan `200 OK` berisi `AttachmentDownloadResponse(url, expiresAt)`.
- **`GET /api/v1/attachments/content`** (`@Hidden`):
  - Query params: `key`, `name`, `mime`, `expires`, `sig`.
  - Panggil `storageService.openStream(key, name, mime, expires, sig)` → kembalikan `ResponseEntity<InputStreamResource>` dengan `Content-Type`, `Content-Disposition: attachment; filename="..."` (sanitized), `X-Content-Type-Options: nosniff`, dan `Cache-Control: private, no-store`.

### 4.4 `API-69`: `DELETE /api/v1/attachments/{attachmentId}`
1. Ambil `TaskAttachment` via `findActiveTaskAttachmentById(attachmentId)` (`404 ATTACHMENT_NOT_FOUND`), ambil `Task` induk, cek `BoardClient.getPermission` (non-member atau `guest` pada `!sharedWithClient` → `404 ATTACHMENT_NOT_FOUND`).
2. Header `If-Match` opsional: bila dikirim (non-blank), validasi dengan `ConcurrencyGuard.requireMatch(ifMatch, attachment.getCreatedAt(), null)`.
3. Cek `BoardStatus.ARCHIVED` → `409 BOARD_ARCHIVED`.
4. Cek izin hapus: diizinkan jika `attachment.getUploadedBy().equals(userId)` ATAU `permission.isOwner()` ATAU `BoardMemberRole.ADMIN`/`BoardMemberRole.PM`; selain itu → `403 FORBIDDEN_TASK_EDIT`.
5. Soft-delete (`deletedAt = Instant.now()`, `deletedBy = userId`), catat `TaskActivities` (`action = TaskActivityAction.ATTACHMENT_REMOVED`, `field = TaskActivityField.ATTACHMENT`, `oldValue = {"value": fileName}`), terbitkan `AttachmentDeletedEvent(attachment.getStorageKey())`.
6. `AttachmentCleanupListener` memanggil `storageService.delete(event.storageKey())` pada `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)`.
7. Kembalikan `200 OK` (`data: null`, `Messages.get("attachment.deleted.success")`).

### 4.5 Integrasi `TaskService#buildDetail`
- `TaskService` menginjeksi `TaskAttachmentRepository` untuk memuat `findActiveByTaskId(taskId)`, menambahkan `uploadedBy` ke batch `userIds` di `buildDetail`, dan memetakan ke `List<TaskDetailResponse.AttachmentResponse>` (menggantikan `List.of()`).

---

## 5. Localization & Constants

Tambahkan key di [`attachment.properties`](../../../src/main/resources/messages/proms/attachment.properties) & [`attachment_en.properties`](../../../src/main/resources/messages/proms/attachment_en.properties):
- `attachment.list.retrieved`, `attachment.uploaded.success`, `attachment.download.retrieved`, `attachment.deleted.success`
- `attachment.error.not_found`, `attachment.error.forbidden_upload`, `attachment.error.forbidden_delete`, `attachment.error.invalid_file`, `attachment.error.too_large`, `attachment.error.blocked_extension`, `attachment.error.mime_not_allowed`, `attachment.error.invalid_download_token`

---

## 6. Testing & Verification

1. **Unit & Controller Tests**:
   - `LocalStorageServiceTest`: `store` dengan `scopeFolder = "tasks"`, `generateDownloadUrl` & `openStream` (valid, tampered signature 403, expired 403, path traversal).
   - `AttachmentServiceTest`: `API-24` (list & 404 guest/non-member), `API-25` (upload 201, `BR-TS-05` empty/size/blocked extension/MIME, `403` viewer/guest, `409` archived, rollback delete storage saat DB error), `API-26` (IDOR 404, 5-min URL), `API-69` (uploader/PM/admin/owner vs member lain `403`, optional `If-Match`, event `AttachmentDeletedEvent`).
   - `AttachmentCleanupListenerTest`: verifikasi `storageService.delete` dipanggil saat `AttachmentDeletedEvent` ditangani.
   - `AttachmentControllerTest` (`standaloneSetup`): `GET/POST/download/DELETE` + `GET /api/v1/attachments/content`.
   - `TaskServiceTest`: verifikasi `buildDetail` mengisi `attachments` dari `TaskAttachmentRepository`.
2. **Quality Gates**:
   - `./mvnw test -Dtest="com.hyperdata.proms.common.storage.*Test,com.hyperdata.proms.module.work.**.*Test"`
   - `./mvnw test -Dtest="ArchitectureTest,OpenApiConfigTest"`
   - `./mvnw spotless:apply && ./mvnw spotless:check`
