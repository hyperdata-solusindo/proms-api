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
}
