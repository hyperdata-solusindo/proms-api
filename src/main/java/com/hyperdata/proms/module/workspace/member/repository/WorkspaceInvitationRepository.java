package com.hyperdata.proms.module.workspace.member.repository;

import com.hyperdata.proms.module.workspace.member.entity.WorkspaceInvitation;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WorkspaceInvitationRepository extends JpaRepository<WorkspaceInvitation, UUID> {

    @Query("""
        SELECT COUNT(wi) > 0
        FROM WorkspaceInvitation wi
        WHERE wi.tenantId = :tenantId
          AND LOWER(wi.email) = LOWER(:email)
          AND wi.acceptedAt IS NULL
          AND wi.revokedAt IS NULL
          AND wi.expiresAt > :now
        """)
    boolean existsActiveInvitationByTenantAndEmail(
        @Param("tenantId")
        UUID tenantId,
        @Param("email")
        String email,
        @Param("now")
        Instant now);
}
