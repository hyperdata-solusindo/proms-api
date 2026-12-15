package com.hyperdata.proms.module.chat.channel.repository;

import com.hyperdata.proms.module.chat.channel.entity.ChatChannel;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatChannelRepository extends JpaRepository<ChatChannel, UUID> {

    @Query("""
        SELECT c FROM ChatChannel c
        WHERE c.tenantId = :tenantId
          AND c.deletedAt IS NULL
          AND NOT EXISTS (
              SELECT 1 FROM ChatChannelMember m
              WHERE m.channelId = c.id
                AND m.tenantId = :tenantId
                AND m.userId = :userId
                AND m.deletedAt IS NULL
                AND m.hiddenAt IS NOT NULL
          )
        ORDER BY c.isDefault DESC, c.createdAt ASC
        """)
    List<ChatChannel> findVisibleChannelsForUser(
        @Param("tenantId")
        UUID tenantId,
        @Param("userId")
        UUID userId);

    @Query("""
        SELECT c FROM ChatChannel c
        WHERE c.tenantId = :tenantId
          AND c.boardId = :boardId
          AND c.scope = 'board'
          AND c.deletedAt IS NULL
          AND c.archivedAt IS NULL
          AND EXISTS (
              SELECT 1 FROM ChatChannelMember m
              WHERE m.channelId = c.id
                AND m.tenantId = :tenantId
                AND m.userId = :userId
                AND m.deletedAt IS NULL
                AND m.hiddenAt IS NULL
          )
        ORDER BY c.isDefault DESC, c.createdAt ASC
        """)
    List<ChatChannel> findVisibleBoardChannelsForUser(
        @Param("tenantId")
        UUID tenantId,
        @Param("boardId")
        UUID boardId,
        @Param("userId")
        UUID userId);

    @Query("""
        SELECT c FROM ChatChannel c
        WHERE c.id = :id
          AND c.tenantId = :tenantId
          AND c.deletedAt IS NULL
        """)
    Optional<ChatChannel> findActiveChannelByIdAndTenantId(
        @Param("id")
        UUID id,
        @Param("tenantId")
        UUID tenantId);

    @Query("""
        SELECT c FROM ChatChannel c
        WHERE c.tenantId = :tenantId
          AND c.type = :directType
          AND c.deletedAt IS NULL
          AND EXISTS (
              SELECT 1 FROM ChatChannelMember m1
              WHERE m1.channelId = c.id
                AND m1.tenantId = :tenantId
                AND m1.userId = :userId1
                AND m1.deletedAt IS NULL
          )
          AND EXISTS (
              SELECT 1 FROM ChatChannelMember m2
              WHERE m2.channelId = c.id
                AND m2.tenantId = :tenantId
                AND m2.userId = :userId2
                AND m2.deletedAt IS NULL
          )
        """)
    Optional<ChatChannel> findDirectChannelBetweenUsers(
        @Param("tenantId")
        UUID tenantId,
        @Param("userId1")
        UUID userId1,
        @Param("userId2")
        UUID userId2,
        @Param("directType")
        String directType);

    @Query("""
        SELECT COUNT(c) > 0 FROM ChatChannel c
        WHERE c.tenantId = :tenantId
          AND c.slug = :slug
          AND c.deletedAt IS NULL
        """)
    boolean existsActiveSlugInTenant(
        @Param("tenantId")
        UUID tenantId,
        @Param("slug")
        String slug);
}
