package com.hyperdata.proms.common.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.storage.driver", havingValue = "local", matchIfMissing = true)
public class LocalStorageService implements StorageService {

    private final StorageProperties properties;

    @Override
    public String store(
        UUID tenantId, String originalFilename, String mimeType, InputStream content, long sizeBytes) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String ext = extractSafeExtension(originalFilename);
        String storageKey = String.format(
            "%s/chat/%04d/%02d/%s%s",
            tenantId, today.getYear(), today.getMonthValue(), UUID.randomUUID(), ext);

        Path root = Path.of(properties.getLocalPath()).toAbsolutePath().normalize();
        Path target = root.resolve(storageKey).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalArgumentException("Invalid storage path");
        }

        try {
            Files.createDirectories(target.getParent());
            Files.copy(content, target, StandardCopyOption.REPLACE_EXISTING);
            log.debug("Stored file for tenantId={} sizeBytes={}", tenantId, sizeBytes);
            return storageKey;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store file", ex);
        }
    }

    @Override
    public void delete(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            return;
        }
        Path root = Path.of(properties.getLocalPath()).toAbsolutePath().normalize();
        Path target = root.resolve(storageKey).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        try {
            Files.deleteIfExists(target);
        } catch (IOException ex) {
            log.warn("Failed to delete file for storageKey={}", storageKey, ex);
        }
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
