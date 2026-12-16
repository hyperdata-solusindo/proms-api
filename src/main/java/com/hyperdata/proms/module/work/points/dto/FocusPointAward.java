package com.hyperdata.proms.module.work.points.dto;

import java.time.Instant;
import java.util.UUID;

public record FocusPointAward(
    UUID sessionId,
    UUID tenantId,
    UUID userId,
    Instant occurredAt) {
}
