package com.hyperdata.proms.module.work.client.dto;

import java.util.UUID;

public record TaskCommentCountDto(UUID taskId, long count) {
}
