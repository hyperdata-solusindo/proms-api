package com.hyperdata.proms.module.work.focus.repository;

import com.hyperdata.proms.module.work.focus.entity.FocusSession;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FocusSessionRepository extends JpaRepository<FocusSession, UUID> {

    @Query("""
            SELECT f FROM FocusSession f
            WHERE f.tenantId = :tenantId
              AND f.userId = :userId
              AND f.startedAt >= :from
              AND f.startedAt < :to
            ORDER BY f.startedAt DESC, f.id DESC
        """)
    List<FocusSession> findUserSessionsInRange(
        @Param("tenantId")
        UUID tenantId,
        @Param("userId")
        UUID userId,
        @Param("from")
        Instant from,
        @Param("to")
        Instant to);

    @Query("""
            SELECT new com.hyperdata.proms.module.work.focus.repository.FocusDurationSum(
                COALESCE(SUM(f.durationSec), 0))
            FROM FocusSession f
            WHERE f.tenantId = :tenantId
              AND f.userId = :userId
              AND f.startedAt >= :from
              AND f.startedAt < :to
        """)
    FocusDurationSum sumUserDurationInRange(
        @Param("tenantId")
        UUID tenantId,
        @Param("userId")
        UUID userId,
        @Param("from")
        Instant from,
        @Param("to")
        Instant to);
}
