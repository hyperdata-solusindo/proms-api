package com.hyperdata.proms.module.chat.channel.repository;

import com.hyperdata.proms.module.chat.channel.entity.ChatChannelMember;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ChatChannelMemberRepository extends JpaRepository<ChatChannelMember, UUID> {

    @Query("""
        SELECT m FROM ChatChannelMember m
        WHERE m.channelId = :channelId
          AND m.tenantId = :tenantId
          AND m.deletedAt IS NULL
        ORDER BY m.joinedAt ASC
        """)
    List<ChatChannelMember> findActiveMembersByChannelId(
        @Param("channelId")
        UUID channelId, @Param("tenantId")
        UUID tenantId);

    @Query("""
        SELECT COUNT(m) > 0 FROM ChatChannelMember m
        WHERE m.channelId = :channelId
          AND m.userId = :userId
          AND m.tenantId = :tenantId
          AND m.deletedAt IS NULL
        """)
    boolean existsActiveMembership(
        @Param("channelId")
        UUID channelId,
        @Param("userId")
        UUID userId,
        @Param("tenantId")
        UUID tenantId);

    @Query("""
        SELECT m FROM ChatChannelMember m
        WHERE m.channelId = :channelId
          AND m.userId = :userId
          AND m.tenantId = :tenantId
          AND m.deletedAt IS NULL
        """)
    Optional<ChatChannelMember> findActiveMembership(
        @Param("channelId")
        UUID channelId,
        @Param("userId")
        UUID userId,
        @Param("tenantId")
        UUID tenantId);
}
