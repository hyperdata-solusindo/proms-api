package com.hyperdata.proms.module.work.client.dto;

import java.util.UUID;

public record BoardTaskCreationContextDto(
    UUID boardId,
    String boardKey,
    String boardName,
    String boardStatus,
    UUID columnId,
    UUID workstreamId,
    String userRole) {
}
