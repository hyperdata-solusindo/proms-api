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
