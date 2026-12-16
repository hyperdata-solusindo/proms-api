package com.hyperdata.proms.module.work.client.dto;

import java.util.UUID;

public record BoardSearchHitDto(
    UUID id,
    String key,
    String name) {
}
