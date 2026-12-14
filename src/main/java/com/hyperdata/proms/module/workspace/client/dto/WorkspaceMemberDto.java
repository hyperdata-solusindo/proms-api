package com.hyperdata.proms.module.workspace.client.dto;

import java.util.UUID;

public record WorkspaceMemberDto(
    UUID id,
    String name,
    String email,
    String avatarUrl) {
}
