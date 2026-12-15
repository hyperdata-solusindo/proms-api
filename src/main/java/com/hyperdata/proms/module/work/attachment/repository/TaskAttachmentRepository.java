package com.hyperdata.proms.module.work.attachment.repository;

import com.hyperdata.proms.module.work.attachment.entity.TaskAttachment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TaskAttachmentRepository extends JpaRepository<TaskAttachment, UUID> {

    @Query("""
            SELECT a FROM TaskAttachment a
            WHERE a.taskId = :taskId
              AND a.deletedAt IS NULL
            ORDER BY a.createdAt DESC
        """)
    List<TaskAttachment> findActiveByTaskId(@Param("taskId")
    UUID taskId);

    @Query("""
            SELECT a FROM TaskAttachment a
            WHERE a.id = :id
              AND a.taskId IS NOT NULL
              AND a.deletedAt IS NULL
        """)
    Optional<TaskAttachment> findActiveTaskAttachmentById(@Param("id")
    UUID id);
}
