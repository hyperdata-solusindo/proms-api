package com.hyperdata.proms.common.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalStorageServiceTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Given valid file content, When store is called, Then file is saved under tenant-isolated path and can be deleted")
    void storeAndDeleteSuccess() throws Exception {
        StorageProperties properties = new StorageProperties();
        properties.setDriver("local");
        properties.setLocalPath(tempDir.toString());

        LocalStorageService service = new LocalStorageService(properties);
        UUID tenantId = UUID.randomUUID();
        byte[] bytes = "hello-proms".getBytes(StandardCharsets.UTF_8);

        String storageKey = service.store(
            tenantId,
            "photo.png",
            "image/png",
            new ByteArrayInputStream(bytes),
            bytes.length);

        assertThat(storageKey).startsWith(tenantId + "/chat/").endsWith(".png");
        Path storedFile = tempDir.resolve(storageKey);
        assertThat(Files.exists(storedFile)).isTrue();
        assertThat(Files.readAllBytes(storedFile)).isEqualTo(bytes);

        service.delete(storageKey);
        assertThat(Files.exists(storedFile)).isFalse();
    }

    @Test
    @DisplayName("Given path traversal in delete, When delete is called, Then throws IllegalArgumentException")
    void deleteRejectsPathTraversal() {
        StorageProperties properties = new StorageProperties();
        properties.setLocalPath(tempDir.toString());
        LocalStorageService service = new LocalStorageService(properties);

        assertThatThrownBy(() -> service.delete("../../etc/passwd"))
            .isInstanceOf(IllegalArgumentException.class);
    }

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
        java.util.Map<String, String> queryParams = parseQuery(uri.getRawQuery());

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

    private static java.util.Map<String, String> parseQuery(String rawQuery) {
        java.util.Map<String, String> map = new java.util.LinkedHashMap<>();
        for (String pair : rawQuery.split("&")) {
            int idx = pair.indexOf('=');
            String k = java.net.URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
            String v = java.net.URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
            map.put(k, v);
        }
        return map;
    }
}
