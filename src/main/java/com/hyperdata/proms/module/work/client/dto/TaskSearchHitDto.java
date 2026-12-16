package com.hyperdata.proms.module.work.client.dto;

import java.util.UUID;

public record TaskSearchHitDto(
    UUID id,
    String key,
    String title,
    String boardName) {
}
