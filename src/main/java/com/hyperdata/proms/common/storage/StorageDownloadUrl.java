package com.hyperdata.proms.common.storage;

import java.time.Instant;

public record StorageDownloadUrl(String url, Instant expiresAt) {
}
