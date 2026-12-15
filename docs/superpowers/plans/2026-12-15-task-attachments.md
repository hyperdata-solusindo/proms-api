# Lampiran Task (`work.attachment`: `API-24`, `API-25`, `API-26`, `API-69`) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Mengimplementasikan manajemen lampiran task (`API-24` list, `API-25` multipart upload ≤ 25 MB, `API-26` signed download URL TTL 5 menit, `API-69` soft-delete + `AFTER_COMMIT` storage delete) di `com.hyperdata.proms.module.work.attachment`, memperluas `common.storage` dengan HMAC-SHA256 signed URL & streaming lokal, serta mengisi `TaskDetailResponse.attachments` pada `TaskService#buildDetail`.

**Architecture:** `common.storage.StorageService` diperluas agar mendukung `scopeFolder` (`tasks`/`chat`), `generateDownloadUrl(...)`, dan `openStream(...)` dengan verifikasi HMAC-SHA256 constant-time. Di domain `work`, `work.attachment` memiliki entitas `TaskAttachment` (`proms.attachments`) sendiri untuk menjaga batas isolasi terhadap `chat.media`, memakai `BoardClient` & `UserClient` via Golden Stack `Lookups`, dan menghapus file fisik secara asinkron setelah commit via `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)`.

**Tech Stack:** Java 21, Spring Boot 4.1.x, Spring Data JPA, Spring Security, MapStruct, JUnit 5 + Mockito + MockMvc (`standaloneSetup`), ArchUnit, Spotless, Maven (`./mvnw`).

**Spec:** [`docs/superpowers/specs/2026-12-15-task-attachments-design.md`](../specs/2026-12-15-task-attachments-design.md)

**GitHub Issues:** Epic [#22](https://github.com/hyperdata-solusindo/proms-api/issues/22) | Sub-issues [#23](https://github.com/hyperdata-solusindo/proms-api/issues/23), [#24](https://github.com/hyperdata-solusindo/proms-api/issues/24), [#25](https://github.com/hyperdata-solusindo/proms-api/issues/25)

## Global Constraints

- **2-Layer Modular Monolith**: Never import `chat.media` classes into `work.attachment`. Cross-domain calls (`work` -> `identity`) MUST go through `UserClient`.
- **DTO Immutability**: Every DTO in `..dto..` MUST be a Java 21 `record`. Never return JPA `@Entity` from Controllers.
- **Entity Rules**: Never use `@Data`; UUID primary keys MUST use `@UuidGenerator(style = UuidGenerator.Style.VERSION_7)`.
- **Zero Hardcoded Secrets**: Never hardcode HMAC secrets in Java or YAML; fall back lazily to an ephemeral `SecureRandom` secret when `app.storage.signing-secret` is blank.
- **Zero Magic Strings & i18n**: Use `AttachmentErrorCode`, `AttachmentLimits`, `TaskErrorCode`, `TaskActivityAction`, `TaskActivityField`, `BoardMemberRole`, `BoardStatus`, `CommonErrorCode`, and `Messages.get(...)`.
- **Git Rule**: Never run `git commit` or `git push` automatically. Format code with `./mvnw spotless:apply`.

---

### Task 1: Perluasan `common.storage` & Whitelist `SecurityConfig`

**Files:**
- Create: `src/main/java/com/hyperdata/proms/common/storage/StorageDownloadUrl.java`
- Modify: `src/main/java/com/hyperdata/proms/common/storage/StorageProperties.java`
- Modify: `src/main/java/com/hyperdata/proms/common/storage/StorageService.java`
- Modify: `src/main/java/com/hyperdata/proms/common/storage/LocalStorageService.java`
- Modify: `src/main/java/com/hyperdata/proms/common/security/SecurityConfig.java`
- Test: `src/test/java/com/hyperdata/proms/common/storage/LocalStorageServiceTest.java`

- [ ] **Step 1: Write failing tests in `LocalStorageServiceTest.java`**

```java
@Test
@DisplayName("Given tasks scopeFolder, When store and generateDownloadUrl and openStream are called, Then signed download works and rejects tampering or expiry")
void storeScopedAndSignedDownloadWorks() throws Exception {
    StorageProperties properties = new StorageProperties();
    properties.setDriver("local");
    properties.setLocalPath(tempDir.toString());

    LocalStorageService service = new LocalStorageService(properties);
    UUID tenantId = UUID.randomUUID();
    byte[] bytes = "task-attachment-bytes".getBytes(StandardCharsets.UTF_8);

    String storageKey = service.store(
        tenantId,
        "tasks",
        "diagram.pdf",
        "application/pdf",
        new ByteArrayInputStream(bytes),
        bytes.length);

    assertThat(storageKey).startsWith(tenantId + "/tasks/").endsWith(".pdf");

    StorageDownloadUrl download = service.generateDownloadUrl(
        storageKey,
        "diagram.pdf",
        "application/pdf",
        java.time.Duration.ofMinutes(5));

    assertThat(download.url()).contains("/api/v1/attachments/content?");
    assertThat(download.expiresAt()).isAfter(java.time.Instant.now());

    java.net.URI uri = java.net.URI.create(download.url());
    Map<String, String> queryParams = parseQuery(uri.getRawQuery());

    try (java.io.InputStream in = service.openStream(
        queryParams.get("key"),
        queryParams.get("name"),
        queryParams.get("mime"),
        Long.parseLong(queryParams.get("expires")),
        queryParams.get("sig"))) {
        assertThat(in.readAllBytes()).isEqualTo(bytes);
    }

    assertThatThrownBy(() -> service.openStream(
        queryParams.get("key"),
        queryParams.get("name"),
        queryParams.get("mime"),
        Long.parseLong(queryParams.get("expires")),
        "tampered-signature"))
        .isInstanceOf(com.hyperdata.proms.common.exception.BusinessException.class);

    assertThatThrownBy(() -> service.openStream(
        queryParams.get("key"),
        queryParams.get("name"),
        queryParams.get("mime"),
        java.time.Instant.now().minusSeconds(60).getEpochSecond(),
        queryParams.get("sig")))
        .isInstanceOf(com.hyperdata.proms.common.exception.BusinessException.class);
}

private static Map<String, String> parseQuery(String rawQuery) {
    Map<String, String> map = new java.util.LinkedHashMap<>();
    for (String pair : rawQuery.split("&")) {
        int idx = pair.indexOf('=');
        String k = java.net.URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
        String v = java.net.URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
        map.put(k, v);
    }
    return map;
}
```

- [ ] **Step 2: Run test to verify failure**

Run: `rtk ./mvnw test -Dtest="LocalStorageServiceTest"`
Expected: FAIL.

- [ ] **Step 3: Implement `StorageDownloadUrl`, `StorageProperties`, `StorageService`, `LocalStorageService`, and update `SecurityConfig`**

`StorageDownloadUrl.java`:
```java
package com.hyperdata.proms.common.storage;

import java.time.Instant;

public record StorageDownloadUrl(String url, Instant expiresAt) {
}
```

Add fields to `StorageProperties.java`:
```java
    private String publicBaseUrl = "";
    private String signingSecret = "";
    private long downloadTtlSeconds = 300L;
```

Update `StorageService.java`:
```java
package com.hyperdata.proms.common.storage;

import java.io.InputStream;
import java.time.Duration;
import java.util.UUID;

public interface StorageService {

    default String store(
        UUID tenantId,
        String originalFilename,
        String mimeType,
        InputStream content,
        long sizeBytes) {
        return store(tenantId, "chat", originalFilename, mimeType, content, sizeBytes);
    }

    String store(
        UUID tenantId,
        String scopeFolder,
        String originalFilename,
        String mimeType,
        InputStream content,
        long sizeBytes);

    StorageDownloadUrl generateDownloadUrl(String storageKey, String fileName, String mimeType, Duration ttl);

    InputStream openStream(String storageKey, String fileName, String mimeType, long expiresEpoch, String signature);

    void delete(String storageKey);
}
```

Update `LocalStorageService.java`:
```java
package com.hyperdata.proms.common.storage;

import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.exception.CommonErrorCode;
import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.storage.driver", havingValue = "local", matchIfMissing = true)
public class LocalStorageService implements StorageService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final int EPHEMERAL_KEY_BYTES = 32;

    private final StorageProperties properties;
    private volatile byte[] ephemeralSecret;

    @Override
    public String store(
        UUID tenantId,
        String scopeFolder,
        String originalFilename,
        String mimeType,
        InputStream content,
        long sizeBytes) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String ext = extractSafeExtension(originalFilename);
        String cleanScope = (scopeFolder == null || scopeFolder.isBlank())
            ? "files"
            : scopeFolder.replaceAll("[^a-zA-Z0-9_-]", "");
        String storageKey = String.format(
            "%s/%s/%04d/%02d/%s%s",
            tenantId, cleanScope, today.getYear(), today.getMonthValue(), UUID.randomUUID(), ext);

        Path target = resolveSafeTarget(storageKey, "Invalid storage path");
        try {
            Files.createDirectories(target.getParent());
            Files.copy(content, target, StandardCopyOption.REPLACE_EXISTING);
            log.debug("Stored file for tenantId={} scope={} sizeBytes={}", tenantId, cleanScope, sizeBytes);
            return storageKey;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store file", ex);
        }
    }

    @Override
    public StorageDownloadUrl generateDownloadUrl(String storageKey, String fileName, String mimeType, Duration ttl) {
        Instant expiresAt = Instant.now().plus(ttl);
        long expiresEpoch = expiresAt.getEpochSecond();
        String sig = sign(storageKey, fileName, mimeType, expiresEpoch);
        String baseUrl = properties.getPublicBaseUrl() != null ? properties.getPublicBaseUrl().trim() : "";
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        String url = baseUrl
            + "/api/v1/attachments/content?key=" + urlEncode(storageKey)
            + "&name=" + urlEncode(fileName)
            + "&mime=" + urlEncode(mimeType)
            + "&expires=" + expiresEpoch
            + "&sig=" + urlEncode(sig);
        return new StorageDownloadUrl(url, expiresAt);
    }

    @Override
    public InputStream openStream(
        String storageKey,
        String fileName,
        String mimeType,
        long expiresEpoch,
        String signature) {
        if (expiresEpoch < Instant.now().getEpochSecond() || signature == null || signature.isBlank()) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN, "Download link expired or invalid",
                HttpStatus.FORBIDDEN);
        }
        String expectedSig = sign(storageKey, fileName, mimeType, expiresEpoch);
        boolean valid = MessageDigest.isEqual(
            expectedSig.getBytes(StandardCharsets.UTF_8),
            signature.getBytes(StandardCharsets.UTF_8));
        if (!valid) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN, "Invalid download signature", HttpStatus.FORBIDDEN);
        }

        Path target = resolveSafeTarget(storageKey, "Invalid storage key");
        if (!Files.exists(target) || !Files.isRegularFile(target)) {
            throw new ResourceNotFoundException("Attachment", storageKey);
        }
        try {
            return Files.newInputStream(target);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to open stored file", ex);
        }
    }

    @Override
    public void delete(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            return;
        }
        Path target = resolveSafeTarget(storageKey, "Invalid storage key");
        try {
            Files.deleteIfExists(target);
        } catch (IOException ex) {
            log.warn("Failed to delete file for storageKey={}", storageKey, ex);
        }
    }

    private Path resolveSafeTarget(String storageKey, String errorMessage) {
        Path root = Path.of(properties.getLocalPath()).toAbsolutePath().normalize();
        Path target = root.resolve(storageKey).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalArgumentException(errorMessage);
        }
        return target;
    }

    private String sign(String storageKey, String fileName, String mimeType, long expiresEpoch) {
        String canonical = storageKey + "|" + fileName + "|" + mimeType + "|" + expiresEpoch;
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(resolveSecretBytes(), HMAC_ALGORITHM));
            byte[] raw = mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to sign download URL", ex);
        }
    }

    private byte[] resolveSecretBytes() {
        String configured = properties.getSigningSecret();
        if (configured != null && !configured.isBlank()) {
            return configured.getBytes(StandardCharsets.UTF_8);
        }
        byte[] current = this.ephemeralSecret;
        if (current == null) {
            synchronized (this) {
                if (this.ephemeralSecret == null) {
                    byte[] generated = new byte[EPHEMERAL_KEY_BYTES];
                    new SecureRandom().nextBytes(generated);
                    this.ephemeralSecret = generated;
                }
                current = this.ephemeralSecret;
            }
        }
        return current;
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    private String extractSafeExtension(String filename) {
        if (filename == null) {
            return "";
        }
        int dotIdx = filename.lastIndexOf('.');
        if (dotIdx < 0 || dotIdx == filename.length() - 1) {
            return "";
        }
        String rawExt = filename.substring(dotIdx).replaceAll("[^a-zA-Z0-9.]", "");
        return rawExt.length() > 10 ? "" : rawExt.toLowerCase();
    }
}
```

In `SecurityConfig.java`, add `.requestMatchers(HttpMethod.GET, "/api/v1/attachments/content").permitAll()` inside `authorizeHttpRequests`.

- [ ] **Step 4: Run tests to verify pass**

Run: `rtk ./mvnw test -Dtest="LocalStorageServiceTest,ChatMediaServiceTest"`
Expected: PASS.

---

### Task 2: Constants, i18n, `TaskAttachment` Entity, Repository, DTOs, Mapper, & Cleanup Listener

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/work/attachment/constant/AttachmentErrorCode.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/attachment/constant/AttachmentLimits.java`
- Modify: `src/main/java/com/hyperdata/proms/module/work/task/constant/TaskActivityAction.java`
- Create: `src/main/resources/messages/proms/attachment.properties`
- Create: `src/main/resources/messages/proms/attachment_en.properties`
- Create: `src/main/java/com/hyperdata/proms/module/work/attachment/entity/TaskAttachment.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/attachment/repository/TaskAttachmentRepository.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/attachment/dto/AttachmentItemResponse.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/attachment/dto/AttachmentDownloadResponse.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/attachment/mapper/AttachmentMapper.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/attachment/event/AttachmentDeletedEvent.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/attachment/event/AttachmentCleanupListener.java`
- Create: `src/test/java/com/hyperdata/proms/module/work/attachment/event/AttachmentCleanupListenerTest.java`

- [ ] **Step 1: Create constants, i18n properties, and update `TaskActivityAction`**

`AttachmentErrorCode.java`:
```java
package com.hyperdata.proms.module.work.attachment.constant;

public final class AttachmentErrorCode {

    public static final String ATTACHMENT_NOT_FOUND = "ATTACHMENT_NOT_FOUND";
    public static final String FORBIDDEN_ATTACHMENT_UPLOAD = "FORBIDDEN_ATTACHMENT_UPLOAD";
    public static final String BR_TS_05 = "BR-TS-05";

    private AttachmentErrorCode() {
    }
}
```

`AttachmentLimits.java`:
```java
package com.hyperdata.proms.module.work.attachment.constant;

import java.util.Set;

public final class AttachmentLimits {

    public static final long MAX_SIZE_BYTES = 26_214_400L;
    public static final long DOWNLOAD_TTL_SECONDS = 300L;
    public static final Set<String> BLOCKED_EXTENSIONS = Set.of(
        ".exe", ".bat", ".cmd", ".sh", ".ps1", ".msi", ".dll", ".vbs", ".js", ".jar", ".php", ".scr", ".com", ".pif");

    private AttachmentLimits() {
    }
}
```

`TaskActivityAction.java`:
```java
package com.hyperdata.proms.module.work.task.constant;

public final class TaskActivityAction {

    private TaskActivityAction() {
    }

    public static final String CREATED = "created";
    public static final String UPDATED = "updated";
    public static final String COMMENTED = "commented";
    public static final String ATTACHMENT_ADDED = "attachment_added";
    public static final String ATTACHMENT_REMOVED = "attachment_removed";
}
```

`attachment.properties`:
```properties
attachment.list.retrieved=Berhasil mengambil daftar lampiran
attachment.uploaded.success=Lampiran diunggah
attachment.download.retrieved=Berhasil mengambil link unduh
attachment.deleted.success=Lampiran dihapus
attachment.error.not_found=Lampiran tidak ditemukan
attachment.error.forbidden_upload=Viewer atau guest tidak memiliki hak untuk mengunggah lampiran
attachment.error.forbidden_delete=Anda tidak memiliki hak untuk menghapus lampiran ini
attachment.error.invalid_file=File lampiran tidak boleh kosong
attachment.error.too_large=Ukuran file melebihi batas maksimal 25 MB
attachment.error.blocked_extension=Ekstensi file tidak diizinkan demi keamanan
attachment.error.mime_not_allowed=Tipe file {0} tidak diizinkan
```

`attachment_en.properties`:
```properties
attachment.list.retrieved=Attachments retrieved successfully
attachment.uploaded.success=Attachment uploaded
attachment.download.retrieved=Download link retrieved successfully
attachment.deleted.success=Attachment deleted
attachment.error.not_found=Attachment not found
attachment.error.forbidden_upload=Viewers or guests are not allowed to upload attachments
attachment.error.forbidden_delete=You are not allowed to delete this attachment
attachment.error.invalid_file=Attachment file cannot be empty
attachment.error.too_large=File size exceeds the 25 MB maximum limit
attachment.error.blocked_extension=File extension is blocked for security reasons
attachment.error.mime_not_allowed=File type {0} is not allowed
```

- [ ] **Step 2: Create `TaskAttachment`, `TaskAttachmentRepository`, DTOs, `AttachmentMapper`, event & listener**

`TaskAttachment.java`:
```java
package com.hyperdata.proms.module.work.attachment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "attachments", schema = "proms")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PROTECTED)
public class TaskAttachment {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "task_id")
    private UUID taskId;

    @Column(name = "comment_id")
    private UUID commentId;

    @Column(name = "file_name", nullable = false)
    private String fileName;

    @Column(name = "mime_type", nullable = false)
    private String mimeType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "storage_key", nullable = false, unique = true)
    private String storageKey;

    @Column(name = "uploaded_by", nullable = false)
    private UUID uploadedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "deleted_by")
    private UUID deletedBy;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}
```

`TaskAttachmentRepository.java`:
```java
package com.hyperdata.proms.module.work.attachment.repository;

import com.hyperdata.proms.module.work.attachment.entity.TaskAttachment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TaskAttachmentRepository extends JpaRepository<TaskAttachment, UUID> {

    @Query("""
            SELECT a FROM TaskAttachment a
            WHERE a.taskId = :taskId
              AND a.deletedAt IS NULL
            ORDER BY a.createdAt DESC
        """)
    List<TaskAttachment> findActiveByTaskId(@Param("taskId")
    UUID taskId);

    @Query("""
            SELECT a FROM TaskAttachment a
            WHERE a.id = :id
              AND a.taskId IS NOT NULL
              AND a.deletedAt IS NULL
        """)
    Optional<TaskAttachment> findActiveTaskAttachmentById(@Param("id")
    UUID id);
}
```

`AttachmentItemResponse.java`:
```java
package com.hyperdata.proms.module.work.attachment.dto;

import com.hyperdata.proms.module.work.client.dto.TaskUserDto;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Representasi lampiran pada task (API-24 / API-25)")
public record AttachmentItemResponse(
    @Schema(description = "UUID lampiran")
    UUID id,
    @Schema(description = "Nama file", example = "foto-panel.jpg")
    String fileName,
    @Schema(description = "MIME type", example = "image/jpeg")
    String mimeType,
    @Schema(description = "Ukuran file dalam byte (maks 25 MB)", example = "482113")
    long sizeBytes,
    @Schema(description = "URL unduh sementara (berlaku 5 menit)")
    String downloadUrl,
    @Schema(description = "Pengunggah")
    TaskUserDto uploadedBy,
    @Schema(description = "Waktu unggah", format = "date-time")
    Instant createdAt) {
}
```

`AttachmentDownloadResponse.java`:
```java
package com.hyperdata.proms.module.work.attachment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "URL unduh sementara lampiran (API-26)")
public record AttachmentDownloadResponse(
    @Schema(description = "Pre-signed atau signed download URL")
    String url,
    @Schema(description = "Waktu kedaluwarsa URL", format = "date-time")
    Instant expiresAt) {
}
```

`AttachmentMapper.java`:
```java
package com.hyperdata.proms.module.work.attachment.mapper;

import com.hyperdata.proms.module.work.attachment.dto.AttachmentItemResponse;
import com.hyperdata.proms.module.work.attachment.entity.TaskAttachment;
import com.hyperdata.proms.module.work.client.dto.TaskUserDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface AttachmentMapper {

    @Mapping(target = "id", source = "attachment.id")
    AttachmentItemResponse toItemResponse(TaskAttachment attachment, String downloadUrl, TaskUserDto uploadedBy);
}
```

`AttachmentDeletedEvent.java`:
```java
package com.hyperdata.proms.module.work.attachment.event;

public record AttachmentDeletedEvent(String storageKey) {
}
```

`AttachmentCleanupListener.java`:
```java
package com.hyperdata.proms.module.work.attachment.event;

import com.hyperdata.proms.common.storage.StorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class AttachmentCleanupListener {

    private final StorageService storageService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAttachmentDeleted(AttachmentDeletedEvent event) {
        if (event != null && event.storageKey() != null && !event.storageKey().isBlank()) {
            log.debug("Deleting physical attachment after commit: storageKey={}", event.storageKey());
            storageService.delete(event.storageKey());
        }
    }
}
```

- [ ] **Step 3: Write `AttachmentCleanupListenerTest.java` and run tests**

```java
package com.hyperdata.proms.module.work.attachment.event;

import static org.mockito.Mockito.verify;

import com.hyperdata.proms.common.storage.StorageService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AttachmentCleanupListenerTest {

    @Mock
    private StorageService storageService;

    @InjectMocks
    private AttachmentCleanupListener listener;

    @Test
    @DisplayName("GIVEN AttachmentDeletedEvent WHEN onAttachmentDeleted THEN deletes from StorageService")
    void givenEvent_whenOnAttachmentDeleted_thenDeletesStorageKey() {
        listener.onAttachmentDeleted(new AttachmentDeletedEvent("tenant/tasks/2026/12/file.pdf"));
        verify(storageService).delete("tenant/tasks/2026/12/file.pdf");
    }
}
```

Run: `rtk ./mvnw test -Dtest="AttachmentCleanupListenerTest,ArchitectureTest"`
Expected: PASS.

---

### Task 3: `AttachmentService` (`API-24`, `API-25`, `API-26`, `API-69`) + Unit Tests

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/work/attachment/service/AttachmentService.java`
- Create: `src/test/java/com/hyperdata/proms/module/work/attachment/service/AttachmentServiceTest.java`

- [ ] **Step 1: Write failing tests in `AttachmentServiceTest.java`**

Cover:
- `listAttachments`: member receives enriched list; guest on `!sharedWithClient` throws `404 TASK_NOT_FOUND`.
- `uploadAttachment`: happy path stores under `"tasks"`, persists `TaskAttachment` & `TaskActivities`, returns `AttachmentItemResponse`; viewer/guest throws `403 FORBIDDEN_ATTACHMENT_UPLOAD`; `.exe` / oversized / disallowed MIME throws `422 BR-TS-05`; DB save failure triggers `storageService.delete(storageKey)`.
- `getDownloadUrl`: returns 5-min signed URL; non-member throws `404 ATTACHMENT_NOT_FOUND`.
- `deleteAttachment`: uploader OR PM/Admin/Owner soft-deletes, logs activity, publishes `AttachmentDeletedEvent`; other member throws `403 FORBIDDEN_TASK_EDIT`; mismatched `If-Match` throws `StaleVersionException`.

```java
package com.hyperdata.proms.module.work.attachment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.storage.StorageDownloadUrl;
import com.hyperdata.proms.common.storage.StorageProperties;
import com.hyperdata.proms.common.storage.StorageService;
import com.hyperdata.proms.module.identity.client.contract.UserClient;
import com.hyperdata.proms.module.identity.client.dto.UserSummaryDto;
import com.hyperdata.proms.module.work.attachment.constant.AttachmentErrorCode;
import com.hyperdata.proms.module.work.attachment.dto.AttachmentDownloadResponse;
import com.hyperdata.proms.module.work.attachment.dto.AttachmentItemResponse;
import com.hyperdata.proms.module.work.attachment.entity.TaskAttachment;
import com.hyperdata.proms.module.work.attachment.event.AttachmentDeletedEvent;
import com.hyperdata.proms.module.work.attachment.mapper.AttachmentMapper;
import com.hyperdata.proms.module.work.attachment.repository.TaskAttachmentRepository;
import com.hyperdata.proms.module.work.board.constant.BoardMemberRole;
import com.hyperdata.proms.module.work.board.constant.BoardStatus;
import com.hyperdata.proms.module.work.client.contract.BoardClient;
import com.hyperdata.proms.module.work.client.dto.BoardPermissionDto;
import com.hyperdata.proms.module.work.task.constant.TaskErrorCode;
import com.hyperdata.proms.module.work.task.entity.Task;
import com.hyperdata.proms.module.work.task.repository.TaskActivityRepository;
import com.hyperdata.proms.module.work.task.repository.TaskRepository;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class AttachmentServiceTest {

    @Mock
    private TaskAttachmentRepository attachmentRepository;
    @Mock
    private TaskRepository taskRepository;
    @Mock
    private TaskActivityRepository taskActivityRepository;
    @Mock
    private BoardClient boardClient;
    @Mock
    private UserClient userClient;
    @Mock
    private StorageService storageService;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private final StorageProperties storageProperties = new StorageProperties();
    private final AttachmentMapper attachmentMapper = Mappers.getMapper(AttachmentMapper.class);
    private AttachmentService attachmentService;

    private UUID tenantId;
    private UUID userId;
    private CurrentUser currentUser;

    @BeforeEach
    void setUp() {
        attachmentService = new AttachmentService(
            attachmentRepository,
            taskRepository,
            taskActivityRepository,
            boardClient,
            userClient,
            storageService,
            storageProperties,
            attachmentMapper,
            eventPublisher);
        tenantId = UUID.randomUUID();
        userId = UUID.randomUUID();
        currentUser = new CurrentUser(userId, "user@proms.co.id", tenantId, "member", 1L);
    }

    @Test
    @DisplayName("GIVEN valid file WHEN uploadAttachment THEN stores in tasks scope, saves DB row, and logs activity")
    void givenValidFile_whenUploadAttachment_thenSavesAndReturnsItem() {
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile(
            "file", "foto-panel.jpg", "image/jpeg", "img-bytes".getBytes(StandardCharsets.UTF_8));

        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(activeTask(taskId, boardId, false)));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.MEMBER, false, BoardStatus.ACTIVE)));
        given(storageService.store(eq(tenantId), eq("tasks"), eq("foto-panel.jpg"), eq("image/jpeg"), any(), anyLong()))
            .willReturn(tenantId + "/tasks/2026/12/uuid.jpg");
        given(attachmentRepository.save(any(TaskAttachment.class))).willAnswer(inv -> {
            TaskAttachment a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            a.setCreatedAt(Instant.now());
            return a;
        });
        given(storageService.generateDownloadUrl(any(), eq("foto-panel.jpg"), eq("image/jpeg"), any()))
            .willReturn(new StorageDownloadUrl("/api/v1/attachments/content?sig=ok", Instant.now().plusSeconds(300)));
        given(userClient.findSummariesByIds(Set.of(userId)))
            .willReturn(List.of(new UserSummaryDto(userId, "Fariz", "fariz@proms.co.id", null)));

        AttachmentItemResponse res = attachmentService.uploadAttachment(taskId, currentUser, file);

        assertThat(res.fileName()).isEqualTo("foto-panel.jpg");
        assertThat(res.downloadUrl()).contains("/api/v1/attachments/content");
        verify(taskActivityRepository).save(any());
    }

    @Test
    @DisplayName("GIVEN blocked extension .exe WHEN uploadAttachment THEN throws BR-TS-05")
    void givenBlockedExtension_whenUploadAttachment_thenThrowsBrTs05() {
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile(
            "file", "malware.exe", "application/octet-stream", "mz".getBytes(StandardCharsets.UTF_8));

        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(activeTask(taskId, boardId, false)));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.MEMBER, false, BoardStatus.ACTIVE)));

        assertThatThrownBy(() -> attachmentService.uploadAttachment(taskId, currentUser, file))
            .isInstanceOf(BusinessException.class)
            .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                .isEqualTo(AttachmentErrorCode.BR_TS_05));
    }

    @Test
    @DisplayName("GIVEN viewer WHEN uploadAttachment THEN throws FORBIDDEN_ATTACHMENT_UPLOAD")
    void givenViewer_whenUploadAttachment_thenThrowsForbidden() {
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile(
            "file", "doc.pdf", "application/pdf", "pdf".getBytes(StandardCharsets.UTF_8));

        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(activeTask(taskId, boardId, false)));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.VIEWER, false, BoardStatus.ACTIVE)));

        assertThatThrownBy(() -> attachmentService.uploadAttachment(taskId, currentUser, file))
            .isInstanceOf(BusinessException.class)
            .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                .isEqualTo(AttachmentErrorCode.FORBIDDEN_ATTACHMENT_UPLOAD));
    }

    @Test
    @DisplayName("GIVEN accessible attachment WHEN getDownloadUrl THEN returns signed URL and expiresAt")
    void givenAccessibleAttachment_whenGetDownloadUrl_thenReturnsSignedUrl() {
        UUID attId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        TaskAttachment att = activeAttachment(attId, taskId, userId);

        given(attachmentRepository.findActiveTaskAttachmentById(attId)).willReturn(Optional.of(att));
        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(activeTask(taskId, boardId, false)));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.MEMBER, false, BoardStatus.ACTIVE)));
        given(storageService.generateDownloadUrl(eq(att.getStorageKey()), eq(att.getFileName()), eq(att.getMimeType()), any()))
            .willReturn(new StorageDownloadUrl("/api/v1/attachments/content?sig=abc", Instant.now().plusSeconds(300)));

        AttachmentDownloadResponse res = attachmentService.getDownloadUrl(attId, currentUser);

        assertThat(res.url()).contains("sig=abc");
    }

    @Test
    @DisplayName("GIVEN non-uploader normal member WHEN deleteAttachment THEN throws FORBIDDEN_TASK_EDIT")
    void givenNonUploaderMember_whenDeleteAttachment_thenThrowsForbidden() {
        UUID attId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        TaskAttachment att = activeAttachment(attId, taskId, UUID.randomUUID());

        given(attachmentRepository.findActiveTaskAttachmentById(attId)).willReturn(Optional.of(att));
        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(activeTask(taskId, boardId, false)));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.MEMBER, false, BoardStatus.ACTIVE)));

        assertThatThrownBy(() -> attachmentService.deleteAttachment(attId, currentUser, null))
            .isInstanceOf(BusinessException.class)
            .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                .isEqualTo(TaskErrorCode.FORBIDDEN_TASK_EDIT));
    }

    @Test
    @DisplayName("GIVEN uploader WHEN deleteAttachment THEN soft-deletes, logs activity, and publishes event")
    void givenUploader_whenDeleteAttachment_thenSoftDeletesAndPublishesEvent() {
        UUID attId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        TaskAttachment att = activeAttachment(attId, taskId, userId);

        given(attachmentRepository.findActiveTaskAttachmentById(attId)).willReturn(Optional.of(att));
        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(activeTask(taskId, boardId, false)));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.MEMBER, false, BoardStatus.ACTIVE)));

        attachmentService.deleteAttachment(attId, currentUser, null);

        assertThat(att.getDeletedAt()).isNotNull();
        assertThat(att.getDeletedBy()).isEqualTo(userId);
        verify(taskActivityRepository).save(any());
        verify(eventPublisher).publishEvent(new AttachmentDeletedEvent(att.getStorageKey()));
    }

    private Task activeTask(UUID taskId, UUID boardId, boolean shared) {
        Task task = new Task();
        task.setId(taskId);
        task.setTenantId(tenantId);
        task.setBoardId(boardId);
        task.setSharedWithClient(shared);
        return task;
    }

    private TaskAttachment activeAttachment(UUID attId, UUID taskId, UUID uploadedBy) {
        TaskAttachment att = new TaskAttachment();
        att.setId(attId);
        att.setTenantId(tenantId);
        att.setTaskId(taskId);
        att.setFileName("diagram.pdf");
        att.setMimeType("application/pdf");
        att.setSizeBytes(1234L);
        att.setStorageKey(tenantId + "/tasks/2026/12/file.pdf");
        att.setUploadedBy(uploadedBy);
        att.setCreatedAt(Instant.now());
        return att;
    }
}
```

- [ ] **Step 2: Run test to verify failure**

Run: `rtk ./mvnw test -Dtest="AttachmentServiceTest"`
Expected: FAIL.

- [ ] **Step 3: Implement `AttachmentService.java`**

```java
package com.hyperdata.proms.module.work.attachment.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.exception.CommonErrorCode;
import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.TenantScoped;
import com.hyperdata.proms.common.storage.StorageDownloadUrl;
import com.hyperdata.proms.common.storage.StorageProperties;
import com.hyperdata.proms.common.storage.StorageService;
import com.hyperdata.proms.common.util.ConcurrencyGuard;
import com.hyperdata.proms.common.util.Lookups;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.identity.client.contract.UserClient;
import com.hyperdata.proms.module.identity.client.dto.UserSummaryDto;
import com.hyperdata.proms.module.work.attachment.constant.AttachmentErrorCode;
import com.hyperdata.proms.module.work.attachment.constant.AttachmentLimits;
import com.hyperdata.proms.module.work.attachment.dto.AttachmentDownloadResponse;
import com.hyperdata.proms.module.work.attachment.dto.AttachmentItemResponse;
import com.hyperdata.proms.module.work.attachment.entity.TaskAttachment;
import com.hyperdata.proms.module.work.attachment.event.AttachmentDeletedEvent;
import com.hyperdata.proms.module.work.attachment.mapper.AttachmentMapper;
import com.hyperdata.proms.module.work.attachment.repository.TaskAttachmentRepository;
import com.hyperdata.proms.module.work.board.constant.BoardMemberRole;
import com.hyperdata.proms.module.work.board.constant.BoardStatus;
import com.hyperdata.proms.module.work.client.contract.BoardClient;
import com.hyperdata.proms.module.work.client.dto.BoardPermissionDto;
import com.hyperdata.proms.module.work.client.dto.TaskUserDto;
import com.hyperdata.proms.module.work.task.constant.TaskActivityAction;
import com.hyperdata.proms.module.work.task.constant.TaskActivityField;
import com.hyperdata.proms.module.work.task.constant.TaskErrorCode;
import com.hyperdata.proms.module.work.task.entity.Task;
import com.hyperdata.proms.module.work.task.entity.TaskActivities;
import com.hyperdata.proms.module.work.task.repository.TaskActivityRepository;
import com.hyperdata.proms.module.work.task.repository.TaskRepository;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@TenantScoped
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AttachmentService {

    private static final String SCOPE_TASKS = "tasks";
    private static final String ACTIVITY_VALUE_KEY = "value";
    private static final int INITIALS_SINGLE_WORD_LENGTH = 2;
    private static final Set<String> READ_ONLY_ROLES = Set.of(BoardMemberRole.VIEWER, BoardMemberRole.GUEST);
    private static final Set<String> DELETE_PRIVILEGED_ROLES = Set.of(
        BoardMemberRole.OWNER, BoardMemberRole.ADMIN, BoardMemberRole.PM);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final TaskAttachmentRepository attachmentRepository;
    private final TaskRepository taskRepository;
    private final TaskActivityRepository taskActivityRepository;
    private final BoardClient boardClient;
    private final UserClient userClient;
    private final StorageService storageService;
    private final StorageProperties storageProperties;
    private final AttachmentMapper attachmentMapper;
    private final ApplicationEventPublisher eventPublisher;

    public List<AttachmentItemResponse> listAttachments(UUID taskId, CurrentUser currentUser) {
        Task task = findActiveTaskOrThrowTaskNotFound(taskId);
        resolveTaskReadPermission(task, currentUser.userId(), CommonErrorCode.TASK_NOT_FOUND, "task.error.not_found");

        List<TaskAttachment> attachments = attachmentRepository.findActiveByTaskId(taskId);
        if (attachments.isEmpty()) {
            return List.of();
        }
        Map<UUID, TaskUserDto> users = loadUsers(Lookups.extractIds(attachments, TaskAttachment::getUploadedBy));
        Duration ttl = downloadTtl();

        return attachments.stream().map(att -> {
            StorageDownloadUrl signed = storageService.generateDownloadUrl(
                att.getStorageKey(), att.getFileName(), att.getMimeType(), ttl);
            return attachmentMapper.toItemResponse(att, signed.url(), users.get(att.getUploadedBy()));
        }).toList();
    }

    @Transactional
    public AttachmentItemResponse uploadAttachment(UUID taskId, CurrentUser currentUser, MultipartFile file) {
        UUID userId = currentUser.userId();
        UUID tenantId = currentUser.activeTenantId();
        Task task = findActiveTaskOrThrowTaskNotFound(taskId);
        BoardPermissionDto permission = resolveTaskReadPermission(
            task, userId, CommonErrorCode.TASK_NOT_FOUND, "task.error.not_found");

        if (BoardStatus.ARCHIVED.equalsIgnoreCase(permission.boardStatus())) {
            throw new BusinessException(
                CommonErrorCode.BOARD_ARCHIVED,
                Messages.get("task.error.board_archived"),
                HttpStatus.CONFLICT);
        }
        if (!permission.isOwner() && READ_ONLY_ROLES.contains(permission.role())) {
            throw new BusinessException(
                AttachmentErrorCode.FORBIDDEN_ATTACHMENT_UPLOAD,
                Messages.get("attachment.error.forbidden_upload"),
                HttpStatus.FORBIDDEN);
        }

        ValidatedFile validated = validateFile(file);
        String storageKey;
        try (InputStream stream = file.getInputStream()) {
            storageKey = storageService.store(
                tenantId, SCOPE_TASKS, validated.fileName(), validated.mimeType(), stream, validated.sizeBytes());
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read uploaded attachment", ex);
        }

        try {
            TaskAttachment entity = new TaskAttachment();
            entity.setTenantId(tenantId);
            entity.setTaskId(taskId);
            entity.setFileName(validated.fileName());
            entity.setMimeType(validated.mimeType());
            entity.setSizeBytes(validated.sizeBytes());
            entity.setStorageKey(storageKey);
            entity.setUploadedBy(userId);

            TaskAttachment saved = attachmentRepository.save(entity);
            recordAttachmentActivity(task, userId, TaskActivityAction.ATTACHMENT_ADDED, null, validated.fileName());

            StorageDownloadUrl signed = storageService.generateDownloadUrl(
                saved.getStorageKey(), saved.getFileName(), saved.getMimeType(), downloadTtl());
            Map<UUID, TaskUserDto> users = loadUsers(Set.of(userId));
            return attachmentMapper.toItemResponse(saved, signed.url(), users.get(userId));
        } catch (RuntimeException ex) {
            storageService.delete(storageKey);
            throw ex;
        }
    }

    public AttachmentDownloadResponse getDownloadUrl(UUID attachmentId, CurrentUser currentUser) {
        TaskAttachment attachment = findAccessibleAttachment(attachmentId, currentUser.userId()).attachment();
        StorageDownloadUrl signed = storageService.generateDownloadUrl(
            attachment.getStorageKey(), attachment.getFileName(), attachment.getMimeType(), downloadTtl());
        return new AttachmentDownloadResponse(signed.url(), signed.expiresAt());
    }

    @Transactional
    public void deleteAttachment(UUID attachmentId, CurrentUser currentUser, String ifMatch) {
        UUID userId = currentUser.userId();
        AccessibleAttachment accessible = findAccessibleAttachment(attachmentId, userId);
        TaskAttachment attachment = accessible.attachment();
        BoardPermissionDto permission = accessible.permission();

        if (ifMatch != null && !ifMatch.isBlank()) {
            ConcurrencyGuard.requireMatch(ifMatch, attachment.getCreatedAt(), null);
        }

        if (BoardStatus.ARCHIVED.equalsIgnoreCase(permission.boardStatus())) {
            throw new BusinessException(
                CommonErrorCode.BOARD_ARCHIVED,
                Messages.get("task.error.board_archived"),
                HttpStatus.CONFLICT);
        }

        boolean canDelete = attachment.getUploadedBy().equals(userId)
            || permission.isOwner()
            || DELETE_PRIVILEGED_ROLES.contains(permission.role());
        if (!canDelete) {
            throw new BusinessException(
                TaskErrorCode.FORBIDDEN_TASK_EDIT,
                Messages.get("attachment.error.forbidden_delete"),
                HttpStatus.FORBIDDEN);
        }

        attachment.setDeletedAt(Instant.now());
        attachment.setDeletedBy(userId);
        attachmentRepository.save(attachment);

        recordAttachmentActivity(
            accessible.task(), userId, TaskActivityAction.ATTACHMENT_REMOVED, attachment.getFileName(), null);
        eventPublisher.publishEvent(new AttachmentDeletedEvent(attachment.getStorageKey()));
    }

    public InputStream openSignedContent(
        String storageKey,
        String fileName,
        String mimeType,
        long expiresEpoch,
        String signature) {
        return storageService.openStream(storageKey, fileName, mimeType, expiresEpoch, signature);
    }

    private record AccessibleAttachment(TaskAttachment attachment, Task task, BoardPermissionDto permission) {
    }

    private AccessibleAttachment findAccessibleAttachment(UUID attachmentId, UUID userId) {
        TaskAttachment attachment = attachmentRepository.findActiveTaskAttachmentById(attachmentId)
            .orElseThrow(() -> new ResourceNotFoundException(
                AttachmentErrorCode.ATTACHMENT_NOT_FOUND,
                Messages.get("attachment.error.not_found")));

        Task task = taskRepository.findActiveById(attachment.getTaskId())
            .orElseThrow(() -> new ResourceNotFoundException(
                AttachmentErrorCode.ATTACHMENT_NOT_FOUND,
                Messages.get("attachment.error.not_found")));

        BoardPermissionDto permission = resolveTaskReadPermission(
            task, userId, AttachmentErrorCode.ATTACHMENT_NOT_FOUND, "attachment.error.not_found");
        return new AccessibleAttachment(attachment, task, permission);
    }

    private Task findActiveTaskOrThrowTaskNotFound(UUID taskId) {
        return taskRepository.findActiveById(taskId)
            .orElseThrow(() -> new ResourceNotFoundException(
                CommonErrorCode.TASK_NOT_FOUND,
                Messages.get("task.error.not_found")));
    }

    private BoardPermissionDto resolveTaskReadPermission(
        Task task,
        UUID userId,
        String notFoundCode,
        String notFoundMsgKey) {
        BoardPermissionDto permission = boardClient.getPermission(task.getBoardId(), userId)
            .orElseThrow(() -> new ResourceNotFoundException(notFoundCode, Messages.get(notFoundMsgKey)));
        if (!permission.isOwner()
            && BoardMemberRole.GUEST.equalsIgnoreCase(permission.role())
            && !task.isSharedWithClient()) {
            throw new ResourceNotFoundException(notFoundCode, Messages.get(notFoundMsgKey));
        }
        return permission;
    }

    private record ValidatedFile(String fileName, String mimeType, long sizeBytes) {
    }

    private ValidatedFile validateFile(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new BusinessException(
                AttachmentErrorCode.BR_TS_05,
                Messages.get("attachment.error.invalid_file"));
        }
        long maxBytes = Math.min(storageProperties.getMaxSizeBytes(), AttachmentLimits.MAX_SIZE_BYTES);
        if (file.getSize() > maxBytes) {
            throw new BusinessException(
                AttachmentErrorCode.BR_TS_05,
                Messages.get("attachment.error.too_large"));
        }
        String fileName = sanitizeFilename(file.getOriginalFilename());
        String ext = extractExtension(fileName);
        if (AttachmentLimits.BLOCKED_EXTENSIONS.contains(ext)) {
            throw new BusinessException(
                AttachmentErrorCode.BR_TS_05,
                Messages.get("attachment.error.blocked_extension"));
        }
        String mimeType = normalizeMimeType(file.getContentType());
        if (mimeType == null || !storageProperties.getAllowedMimeTypes().contains(mimeType)) {
            throw new BusinessException(
                AttachmentErrorCode.BR_TS_05,
                Messages.get("attachment.error.mime_not_allowed", mimeType));
        }
        return new ValidatedFile(fileName, mimeType, file.getSize());
    }

    private void recordAttachmentActivity(
        Task task,
        UUID actorId,
        String action,
        String oldFileName,
        String newFileName) {
        TaskActivities activity = new TaskActivities();
        activity.setTenantId(task.getTenantId());
        activity.setTaskId(task.getId());
        activity.setActorId(actorId);
        activity.setAction(action);
        activity.setField(TaskActivityField.ATTACHMENT);
        activity.setOldValue(toActivityJson(oldFileName));
        activity.setNewValue(toActivityJson(newFileName));
        taskActivityRepository.save(activity);
    }

    private Duration downloadTtl() {
        long seconds = storageProperties.getDownloadTtlSeconds() > 0
            ? storageProperties.getDownloadTtlSeconds()
            : AttachmentLimits.DOWNLOAD_TTL_SECONDS;
        return Duration.ofSeconds(seconds);
    }

    private Map<UUID, TaskUserDto> loadUsers(Set<UUID> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return Lookups.toMap(
            userClient.findSummariesByIds(userIds),
            UserSummaryDto::id,
            u -> new TaskUserDto(u.id(), u.name(), initials(u.name()), u.avatarUrl()));
    }

    private static String toActivityJson(String value) {
        if (value == null) {
            return null;
        }
        try {
            return JSON.writeValueAsString(Collections.singletonMap(ACTIVITY_VALUE_KEY, value));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize attachment activity", e);
        }
    }

    private static String normalizeMimeType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return null;
        }
        int semi = contentType.indexOf(';');
        String base = semi >= 0 ? contentType.substring(0, semi) : contentType;
        return base.trim().toLowerCase(Locale.ROOT);
    }

    private static String sanitizeFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return "file";
        }
        String nameOnly = filename.replace("\\", "/");
        int lastSlash = nameOnly.lastIndexOf('/');
        if (lastSlash >= 0) {
            nameOnly = nameOnly.substring(lastSlash + 1);
        }
        return nameOnly.isBlank() ? "file" : nameOnly;
    }

    private static String extractExtension(String filename) {
        int dotIdx = filename.lastIndexOf('.');
        if (dotIdx < 0 || dotIdx == filename.length() - 1) {
            return "";
        }
        return filename.substring(dotIdx).toLowerCase(Locale.ROOT);
    }

    private static String initials(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(INITIALS_SINGLE_WORD_LENGTH, parts[0].length()))
                .toUpperCase(Locale.ROOT);
        }
        return (parts[0].substring(0, 1) + parts[1].substring(0, 1)).toUpperCase(Locale.ROOT);
    }
}
```

- [ ] **Step 4: Run test to verify pass**

Run: `rtk ./mvnw test -Dtest="AttachmentServiceTest"`
Expected: PASS.

---

### Task 4: `AttachmentApi`, `AttachmentController`, & Controller Tests

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/work/attachment/controller/AttachmentApi.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/attachment/controller/AttachmentController.java`
- Create: `src/test/java/com/hyperdata/proms/module/work/attachment/controller/AttachmentControllerTest.java`

- [ ] **Step 1: Write failing tests in `AttachmentControllerTest.java`**

```java
package com.hyperdata.proms.module.work.attachment.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyperdata.proms.common.exception.GlobalExceptionHandler;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.work.attachment.dto.AttachmentDownloadResponse;
import com.hyperdata.proms.module.work.attachment.dto.AttachmentItemResponse;
import com.hyperdata.proms.module.work.attachment.service.AttachmentService;
import com.hyperdata.proms.module.work.client.dto.TaskUserDto;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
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
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class AttachmentControllerTest {

    @Mock
    private AttachmentService attachmentService;

    @InjectMocks
    private AttachmentController controller;

    private MockMvc mockMvc;
    private CurrentUser currentUser;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
        currentUser = new CurrentUser(UUID.randomUUID(), "user@proms.co.id", UUID.randomUUID(), "member", 1L);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(currentUser, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GIVEN authenticated user WHEN GET /api/v1/tasks/{taskId}/attachments THEN returns 200")
    void givenAuthenticatedUser_whenListAttachments_thenReturns200() throws Exception {
        UUID taskId = UUID.randomUUID();
        AttachmentItemResponse item = new AttachmentItemResponse(
            UUID.randomUUID(), "panel.jpg", "image/jpeg", 1024L,
            "/api/v1/attachments/content?sig=ok",
            new TaskUserDto(currentUser.userId(), "Fariz", "FA", null),
            Instant.now());

        given(attachmentService.listAttachments(taskId, currentUser)).willReturn(List.of(item));

        mockMvc.perform(get("/api/v1/tasks/{taskId}/attachments", taskId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200))
            .andExpect(jsonPath("$.data[0].fileName").value("panel.jpg"));
    }

    @Test
    @DisplayName("GIVEN multipart file WHEN POST /api/v1/tasks/{taskId}/attachments THEN returns 201")
    void givenMultipartFile_whenUploadAttachment_thenReturns201() throws Exception {
        UUID taskId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile(
            "file", "panel.jpg", "image/jpeg", "img".getBytes(StandardCharsets.UTF_8));
        AttachmentItemResponse item = new AttachmentItemResponse(
            UUID.randomUUID(), "panel.jpg", "image/jpeg", 3L,
            "/api/v1/attachments/content?sig=ok",
            new TaskUserDto(currentUser.userId(), "Fariz", "FA", null),
            Instant.now());

        given(attachmentService.uploadAttachment(eq(taskId), eq(currentUser), any())).willReturn(item);

        mockMvc.perform(multipart("/api/v1/tasks/{taskId}/attachments", taskId)
            .file(file)
            .header("Idempotency-Key", "7f3c2a1e-mob-0001"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.statusCode").value(201))
            .andExpect(jsonPath("$.data.fileName").value("panel.jpg"));
    }

    @Test
    @DisplayName("GIVEN attachmentId WHEN GET /api/v1/attachments/{id}/download THEN returns 200 with url")
    void givenAttachmentId_whenGetDownloadUrl_thenReturns200() throws Exception {
        UUID attId = UUID.randomUUID();
        given(attachmentService.getDownloadUrl(attId, currentUser))
            .willReturn(new AttachmentDownloadResponse("/api/v1/attachments/content?sig=ok", Instant.now().plusSeconds(300)));

        mockMvc.perform(get("/api/v1/attachments/{attachmentId}/download", attId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200))
            .andExpect(jsonPath("$.data.url").value("/api/v1/attachments/content?sig=ok"));
    }

    @Test
    @DisplayName("GIVEN attachmentId WHEN DELETE /api/v1/attachments/{id} THEN returns 200 with null data")
    void givenAttachmentId_whenDeleteAttachment_thenReturns200() throws Exception {
        UUID attId = UUID.randomUUID();

        mockMvc.perform(delete("/api/v1/attachments/{attachmentId}", attId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200));
    }

    @Test
    @DisplayName("GIVEN signed params WHEN GET /api/v1/attachments/content THEN streams bytes with security headers")
    void givenSignedParams_whenDownloadContent_thenStreamsWithSecurityHeaders() throws Exception {
        given(attachmentService.openSignedContent("k", "panel.jpg", "image/jpeg", 9999999999L, "sig"))
            .willReturn(new ByteArrayInputStream("ok".getBytes(StandardCharsets.UTF_8)));

        mockMvc.perform(get("/api/v1/attachments/content")
            .param("key", "k")
            .param("name", "panel.jpg")
            .param("mime", "image/jpeg")
            .param("expires", "9999999999")
            .param("sig", "sig"))
            .andExpect(status().isOk())
            .andExpect(header().string("X-Content-Type-Options", "nosniff"))
            .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"panel.jpg\""));
    }
}
```

- [ ] **Step 2: Run test to verify failure**

Run: `rtk ./mvnw test -Dtest="AttachmentControllerTest"`
Expected: FAIL.

- [ ] **Step 3: Create `AttachmentApi.java` & `AttachmentController.java`**

`AttachmentApi.java`:
```java
package com.hyperdata.proms.module.work.attachment.controller;

import com.hyperdata.proms.common.docs.annotation.ApiResponseNotFound;
import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.module.work.attachment.dto.AttachmentDownloadResponse;
import com.hyperdata.proms.module.work.attachment.dto.AttachmentItemResponse;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Tasks", description = "Task saya, detail task, pembaruan, pemindahan kolom, lampiran, dan riwayat aktivitas")
@RequestMapping("/api/v1")
public interface AttachmentApi {

    @Operation(summary = "Daftar Lampiran Task", description = "API-24. Mengambil daftar lampiran aktif milik task.")
    @ApiResponse(responseCode = "200", description = "Daftar lampiran berhasil diambil")
    @ApiResponseNotFound
    @GetMapping("/tasks/{taskId}/attachments")
    RestResponse<List<AttachmentItemResponse>> listAttachments(
        @Parameter(description = "UUID task", required = true)
        @PathVariable("taskId")
        UUID taskId);

    @Operation(
        summary = "Unggah Lampiran Task",
        description = "API-25. Mengunggah file lampiran multipart ke task (maksimal 25 MB).")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Lampiran berhasil diunggah"),
        @ApiResponse(
            responseCode = "403",
            description = "FORBIDDEN_ATTACHMENT_UPLOAD: viewer/guest tidak boleh mengunggah lampiran",
            content = @Content(schema = @Schema(implementation = RestResponse.class))),
        @ApiResponse(
            responseCode = "409",
            description = "BOARD_ARCHIVED",
            content = @Content(schema = @Schema(implementation = RestResponse.class))),
        @ApiResponse(
            responseCode = "422",
            description = "BR-TS-05: file kosong, melebihi 25 MB, ekstensi berbahaya, atau MIME tidak diizinkan",
            content = @Content(schema = @Schema(implementation = RestResponse.class)))
    })
    @ApiResponseNotFound
    @PostMapping(value = "/tasks/{taskId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    RestResponse<AttachmentItemResponse> uploadAttachment(
        @Parameter(description = "UUID task", required = true)
        @PathVariable("taskId")
        UUID taskId,
        @Parameter(description = "Idempotency key opsional", required = false)
        @RequestHeader(value = "Idempotency-Key", required = false)
        String idempotencyKey,
        @RequestPart("file")
        MultipartFile file);

    @Operation(
        summary = "Link Unduh Lampiran",
        description = "API-26. Mengembalikan URL unduh sementara yang berlaku selama 5 menit.")
    @ApiResponse(responseCode = "200", description = "Link unduh berhasil dibuat")
    @ApiResponseNotFound
    @GetMapping("/attachments/{attachmentId}/download")
    RestResponse<AttachmentDownloadResponse> getDownloadUrl(
        @Parameter(description = "UUID lampiran", required = true)
        @PathVariable("attachmentId")
        UUID attachmentId);

    @Operation(
        summary = "Hapus Lampiran",
        description = "API-69. Melakukan soft-delete lampiran dan menghapus file fisik setelah transaksi commit.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Lampiran berhasil dihapus"),
        @ApiResponse(
            responseCode = "403",
            description = "FORBIDDEN_TASK_EDIT: bukan pengunggah atau PM/Admin/Owner",
            content = @Content(schema = @Schema(implementation = RestResponse.class))),
        @ApiResponse(
            responseCode = "409",
            description = "BOARD_ARCHIVED / STALE_VERSION",
            content = @Content(schema = @Schema(implementation = RestResponse.class)))
    })
    @ApiResponseNotFound
    @DeleteMapping("/attachments/{attachmentId}")
    RestResponse<Void> deleteAttachment(
        @Parameter(description = "UUID lampiran", required = true)
        @PathVariable("attachmentId")
        UUID attachmentId,
        @Parameter(description = "Versi ETag opsional", required = false)
        @RequestHeader(value = "If-Match", required = false)
        String ifMatch);

    @Hidden
    @GetMapping("/attachments/content")
    ResponseEntity<InputStreamResource> streamSignedContent(
        @RequestParam("key")
        String key,
        @RequestParam("name")
        String name,
        @RequestParam("mime")
        String mime,
        @RequestParam("expires")
        long expires,
        @RequestParam("sig")
        String sig);
}
```

`AttachmentController.java`:
```java
package com.hyperdata.proms.module.work.attachment.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.SecurityContextHelper;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.work.attachment.dto.AttachmentDownloadResponse;
import com.hyperdata.proms.module.work.attachment.dto.AttachmentItemResponse;
import com.hyperdata.proms.module.work.attachment.service.AttachmentService;
import java.io.InputStream;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
public class AttachmentController implements AttachmentApi {

    private final AttachmentService attachmentService;

    @Override
    public RestResponse<List<AttachmentItemResponse>> listAttachments(UUID taskId) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.ok(
            attachmentService.listAttachments(taskId, currentUser),
            Messages.get("attachment.list.retrieved"));
    }

    @Override
    public RestResponse<AttachmentItemResponse> uploadAttachment(
        UUID taskId,
        String idempotencyKey,
        MultipartFile file) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.created(
            attachmentService.uploadAttachment(taskId, currentUser, file),
            Messages.get("attachment.uploaded.success"));
    }

    @Override
    public RestResponse<AttachmentDownloadResponse> getDownloadUrl(UUID attachmentId) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.ok(
            attachmentService.getDownloadUrl(attachmentId, currentUser),
            Messages.get("attachment.download.retrieved"));
    }

    @Override
    public RestResponse<Void> deleteAttachment(UUID attachmentId, String ifMatch) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        attachmentService.deleteAttachment(attachmentId, currentUser, ifMatch);
        return RestResponse.ok(null, Messages.get("attachment.deleted.success"));
    }

    @Override
    public ResponseEntity<InputStreamResource> streamSignedContent(
        String key,
        String name,
        String mime,
        long expires,
        String sig) {
        InputStream stream = attachmentService.openSignedContent(key, name, mime, expires, sig);
        String safeName = (name == null || name.isBlank()) ? "attachment" : name.replace("\"", "");
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(mime);
        } catch (IllegalArgumentException ex) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
            .contentType(mediaType)
            .cacheControl(CacheControl.noStore().mustRevalidate())
            .header("X-Content-Type-Options", "nosniff")
            .header(
                HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(safeName).build().toString())
            .body(new InputStreamResource(stream));
    }
}
```

- [ ] **Step 4: Run test to verify pass**

Run: `rtk ./mvnw test -Dtest="AttachmentControllerTest"`
Expected: PASS.

---

### Task 5: Integrasi `TaskService#buildDetail` (`attachments`) & Quality Gates

**Files:**
- Modify: `src/main/java/com/hyperdata/proms/module/work/task/service/TaskService.java`
- Modify: `src/test/java/com/hyperdata/proms/module/work/task/service/TaskServiceTest.java`

- [ ] **Step 1: Update `TaskServiceTest.java` to mock `TaskAttachmentRepository` & assert `detail.attachments()`**

Add `@Mock private TaskAttachmentRepository taskAttachmentRepository;` to `TaskServiceTest`, pass it to `TaskService`, and in `createTask` / `getTaskDetail` assert `detail.attachments()` contains the mapped `TaskDetailResponse.AttachmentResponse`.

- [ ] **Step 2: Update `TaskService.java` (`buildDetail`)**

Inject `private final TaskAttachmentRepository taskAttachmentRepository;` into `TaskService.java`.
In `buildDetail(Task task, BoardPermissionDto permission)`:
```java
        List<TaskAttachment> attachments = taskAttachmentRepository.findActiveByTaskId(taskId);
        List<UUID> assigneeIds = taskAssigneeRepository.findAssigneeUserIds(taskId);
        Set<UUID> userIds = Lookups.combineIds(
            assigneeIds,
            Lookups.extractIds(attachments, TaskAttachment::getUploadedBy),
            task.getCreatedBy() == null ? Set.of() : Set.of(task.getCreatedBy()));
        Map<UUID, TaskUserDto> users = loadUsers(userIds);
...
        List<TaskDetailResponse.AttachmentResponse> attachmentResponses = Lookups.map(
            attachments,
            att -> new TaskDetailResponse.AttachmentResponse(
                att.getId(),
                att.getFileName(),
                att.getMimeType(),
                att.getSizeBytes(),
                users.get(att.getUploadedBy()),
                att.getCreatedAt()));
```
Pass `attachmentResponses` instead of `List.of()` into `taskMapper.toDetailResponse(...)`.

- [ ] **Step 3: Format and run all quality gates**

Run:
1. `rtk ./mvnw spotless:apply`
2. `rtk ./mvnw test -Dtest="com.hyperdata.proms.common.storage.*Test,com.hyperdata.proms.module.work.**.*Test,ArchitectureTest,OpenApiConfigTest"`
3. `rtk ./mvnw clean verify`
Expected: PASS across all tests, ArchUnit, OpenAPI, Spotless, and JaCoCo. Do not auto-commit.
