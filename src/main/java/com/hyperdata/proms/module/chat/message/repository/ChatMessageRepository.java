package com.hyperdata.proms.module.chat.message.repository;

import com.hyperdata.proms.module.chat.message.entity.ChatMessage;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ChatMessageRepository extends JpaRepository<ChatMessage, UUID> {

    @Query("""
        SELECT m FROM ChatMessage m
        WHERE m.id = :id
          AND m.deletedAt IS NULL
        """)
    Optional<ChatMessage> findActiveMessageById(@Param("id")
    UUID id);

    @Query("""
        SELECT m FROM ChatMessage m
        WHERE m.id = :id
          AND m.channelId = :channelId
          AND m.deletedAt IS NULL
        """)
    Optional<ChatMessage> findActiveMessageByIdAndChannelId(
        @Param("id")
        UUID id, @Param("channelId")
        UUID channelId);

    @Query("""
        SELECT m FROM ChatMessage m
        WHERE m.channelId = :channelId
          AND m.deletedAt IS NULL
          AND (:clearedAt IS NULL OR m.createdAt > :clearedAt)
          AND (:beforeCreatedAt IS NULL OR m.createdAt < :beforeCreatedAt
               OR (m.createdAt = :beforeCreatedAt AND m.id < :beforeId))
          AND (:afterCreatedAt IS NULL OR m.createdAt > :afterCreatedAt
               OR (m.createdAt = :afterCreatedAt AND m.id > :afterId))
        ORDER BY m.createdAt DESC, m.id DESC
        """)
    List<ChatMessage> findActiveMessagesByChannelId(
        @Param("channelId")
        UUID channelId,
        @Param("clearedAt")
        Instant clearedAt,
        @Param("beforeCreatedAt")
        Instant beforeCreatedAt,
        @Param("beforeId")
        UUID beforeId,
        @Param("afterCreatedAt")
        Instant afterCreatedAt,
        @Param("afterId")
        UUID afterId,
        Pageable pageable);
}
