package com.hyperdata.proms.module.chat.message.repository;

import com.hyperdata.proms.module.chat.message.entity.ChatReaction;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ChatReactionRepository extends JpaRepository<ChatReaction, UUID> {

    @Query("""
        SELECT r
        FROM ChatReaction r
        WHERE r.tenantId = :tenantId
          AND r.messageId = :messageId
          AND r.userId = :userId
          AND r.emoji = :emoji
        """)
    Optional<ChatReaction> findReactionByMessageAndUserAndEmoji(
        @Param("tenantId")
        UUID tenantId,
        @Param("messageId")
        UUID messageId,
        @Param("userId")
        UUID userId,
        @Param("emoji")
        String emoji);

    @Query("""
        SELECT r
        FROM ChatReaction r
        WHERE r.tenantId = :tenantId
          AND r.messageId = :messageId
        ORDER BY r.createdAt ASC, r.id ASC
        """)
    List<ChatReaction> findReactionsByMessageId(
        @Param("tenantId")
        UUID tenantId,
        @Param("messageId")
        UUID messageId);
}
