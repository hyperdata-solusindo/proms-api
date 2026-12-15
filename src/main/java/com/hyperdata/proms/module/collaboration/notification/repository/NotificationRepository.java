package com.hyperdata.proms.module.collaboration.notification.repository;

import com.hyperdata.proms.module.collaboration.notification.dto.NotificationTypeCountDto;
import com.hyperdata.proms.module.collaboration.notification.entity.Notification;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    Optional<Notification> findByIdAndRecipientId(UUID id, UUID recipientId);

    @Query("""
            SELECT new com.hyperdata.proms.module.collaboration.notification.dto.NotificationTypeCountDto(
                n.type,
                SUM(CASE WHEN n.readAt IS NULL THEN 1L ELSE 0L END),
                COUNT(n.id)
            )
            FROM Notification n
            WHERE n.recipientId = :recipientId
              AND n.archivedAt IS NULL
            GROUP BY n.type
        """)
    List<NotificationTypeCountDto> countActiveByRecipientGroupedByType(@Param("recipientId")
    UUID recipientId);

    @Query("""
            SELECT COUNT(n.id)
            FROM Notification n
            WHERE n.recipientId = :recipientId
              AND n.archivedAt IS NULL
              AND n.snoozedUntil > :now
        """)
    long countSnoozedByRecipient(@Param("recipientId")
    UUID recipientId, @Param("now")
    Instant now);

    @Modifying
    @Query("""
            UPDATE Notification n
            SET n.readAt = :now
            WHERE n.recipientId = :recipientId
              AND n.readAt IS NULL
              AND n.archivedAt IS NULL
        """)
    int markAllAsReadByRecipient(@Param("recipientId")
    UUID recipientId, @Param("now")
    Instant now);

    @Query(value = """
            SELECT n.*
            FROM proms.notifications n
            WHERE n.recipient_id = :recipientId
              AND n.archived_at IS NULL
              AND (:type IS NULL OR n.type = :type)
              AND (:unreadOnly = false OR n.read_at IS NULL)
              AND (CASE WHEN :snoozed THEN n.snoozed_until > :now
                        ELSE (n.snoozed_until IS NULL OR n.snoozed_until <= :now) END)
              AND (CAST(:q AS text) IS NULL OR n.payload->>'text' ILIKE '%' || CAST(:q AS text) || '%')
              AND (CAST(:fromAt AS timestamptz) IS NULL OR n.created_at >= CAST(:fromAt AS timestamptz))
              AND (CAST(:toAt AS timestamptz) IS NULL OR n.created_at <= CAST(:toAt AS timestamptz))
              AND (:hasCursor = false OR (n.created_at, n.id) < (:cursorCreatedAt, :cursorId))
            ORDER BY n.created_at DESC, n.id DESC
            LIMIT :limitPlusOne
        """, nativeQuery = true)
    List<Notification> findInboxPage(
        @Param("recipientId")
        UUID recipientId,
        @Param("type")
        String type,
        @Param("unreadOnly")
        boolean unreadOnly,
        @Param("snoozed")
        boolean snoozed,
        @Param("now")
        Instant now,
        @Param("q")
        String q,
        @Param("fromAt")
        Instant fromAt,
        @Param("toAt")
        Instant toAt,
        @Param("hasCursor")
        boolean hasCursor,
        @Param("cursorCreatedAt")
        Instant cursorCreatedAt,
        @Param("cursorId")
        UUID cursorId,
        @Param("limitPlusOne")
        int limitPlusOne);
}
