package com.hyperdata.proms.module.work.focus.dto;

import java.util.List;

public record FocusSessionListResult(
    List<FocusSessionResponse> sessions,
    FocusMetaResponse meta) {
}
