package com.hyperdata.proms.module.work.board.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.hyperdata.proms.module.work.board.constant.BoardMemberRole;
import com.hyperdata.proms.module.work.board.entity.BoardInvitation;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class BoardInvitationRepositoryTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private BoardInvitationRepository invitationRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("Harus dapat mengambil daftar invitation yang masih pending untuk sebuah board")
    void shouldFindPendingInvitationsByBoardId() {
        UUID tenantId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        UUID invitedBy = UUID.randomUUID();

        jdbcTemplate.update(
            "INSERT INTO platform.tenants (id, slug, name) VALUES (?, ?, ?)",
            tenantId, "tenant-" + tenantId, "Test Tenant");
        jdbcTemplate.update(
            "INSERT INTO platform.users (id, idp_subject, email, full_name, password) VALUES (?, ?, ?, ?, ?)",
            invitedBy, "sub-" + invitedBy, "inviter-" + invitedBy + "@contoh.id", "Inviter", "hash");
        jdbcTemplate.update(
            "INSERT INTO proms.boards (id, tenant_id, key, name, owner_id, created_by) VALUES (?, ?, ?, ?, ?, ?)",
            boardId, tenantId, "TEST", "Test Board", invitedBy, invitedBy);

        BoardInvitation inv1 = BoardInvitation.builder()
            .tenantId(tenantId)
            .boardId(boardId)
            .email("budi@contoh.id")
            .boardRole(BoardMemberRole.ADMIN)
            .tokenHash("hash123")
            .invitedBy(invitedBy)
            .expiresAt(Instant.now().plusSeconds(3600))
            .build();

        BoardInvitation invExpired = BoardInvitation.builder()
            .tenantId(tenantId)
            .boardId(boardId)
            .email("lama@contoh.id")
            .boardRole(BoardMemberRole.ADMIN)
            .tokenHash("hash456")
            .invitedBy(invitedBy)
            .expiresAt(Instant.now().minusSeconds(3600))
            .build();

        invitationRepository.saveAndFlush(inv1);
        invitationRepository.saveAndFlush(invExpired);
        entityManager.clear();

        var pending = invitationRepository.findPendingByBoardId(tenantId, boardId, Instant.now());
        assertThat(pending).hasSize(1);
        assertThat(pending.get(0).getEmail()).isEqualTo("budi@contoh.id");
    }
}
