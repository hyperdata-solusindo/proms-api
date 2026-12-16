package com.hyperdata.proms.module.work.task.repository;

import java.util.UUID;

public interface TaskSearchProjection {

    UUID getId();

    String getKey();

    String getTitle();

    String getBoardName();
}
