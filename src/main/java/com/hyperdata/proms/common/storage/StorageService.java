package com.hyperdata.proms.common.storage;

import java.io.InputStream;
import java.util.UUID;

public interface StorageService {

    /**
     * Stores a file in tenant-isolated storage and returns its unique storage key.
     */
    String store(UUID tenantId, String originalFilename, String mimeType, InputStream content, long sizeBytes);

    /**
     * Deletes a previously stored file by its storage key.
     */
    void delete(String storageKey);
}
