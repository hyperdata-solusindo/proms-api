package com.hyperdata.proms.module.work.comment.repository;

import com.hyperdata.proms.module.work.client.dto.TaskCommentCountDto;
import com.hyperdata.proms.module.work.comment.entity.Comment;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CommentRepository extends JpaRepository<Comment, UUID> {

    @Query("""
            SELECT c FROM Comment c
            WHERE c.taskId = :taskId
              AND c.deletedAt IS NULL
              AND (:guestOnly = false OR c.visibility = :clientVisibility)
            ORDER BY c.createdAt DESC, c.id DESC
        """)
    List<Comment> findLatestVisibleByTaskId(
        @Param("taskId")
        UUID taskId,
        @Param("guestOnly")
        boolean guestOnly,
        @Param("clientVisibility")
        String clientVisibility,
        Limit limit);

    @Query("""
            SELECT c FROM Comment c
            WHERE c.taskId = :taskId
              AND c.deletedAt IS NULL
              AND (:guestOnly = false OR c.visibility = :clientVisibility)
              AND (c.createdAt < :cursorCreatedAt
                   OR (c.createdAt = :cursorCreatedAt AND c.id < :cursorId))
            ORDER BY c.createdAt DESC, c.id DESC
        """)
    List<Comment> findOlderVisibleByTaskId(
        @Param("taskId")
        UUID taskId,
        @Param("guestOnly")
        boolean guestOnly,
        @Param("clientVisibility")
        String clientVisibility,
        @Param("cursorCreatedAt")
        Instant cursorCreatedAt,
        @Param("cursorId")
        UUID cursorId,
        Limit limit);

    @Query("""
            SELECT new com.hyperdata.proms.module.work.client.dto.TaskCommentCountDto(c.taskId, COUNT(c.id))
            FROM Comment c
            WHERE c.taskId IN :taskIds
              AND c.deletedAt IS NULL
            GROUP BY c.taskId
        """)
    List<TaskCommentCountDto> countActiveGroupedByTaskIds(@Param("taskIds")
    Collection<UUID> taskIds);
}
