package com.hyperdata.proms.integrations.collaboration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.common.support.AbstractIntegrationTest;
import com.hyperdata.proms.module.collaboration.notification.constant.ApprovalEntityType;
import com.hyperdata.proms.module.collaboration.notification.constant.NotificationDecision;
import com.hyperdata.proms.module.collaboration.notification.constant.NotificationType;
import com.hyperdata.proms.module.identity.auth.dto.LoginRequest;
import com.hyperdata.proms.module.workspace.member.constant.WorkspaceRole;
import io.qameta.allure.Allure;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

@Epic("Collaboration")
@Feature("Inbox Notifications (API-05..08)")
class NotificationIntegrationTest extends AbstractIntegrationTest {

    private static final String RAW_PASSWORD = "SecretPassword123!";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @DisplayName("GIVEN dua notifikasi unread WHEN list, update satu, dan read-all THEN status dan meta inbox akurat")
    void shouldListUpdateAndMarkAllNotifications() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        String recipientEmail = "inbox-e2e-" + recipientId + "@hyperdata.co.id";
        String actorEmail = "actor-e2e-" + actorId + "@hyperdata.co.id";

        UUID[] notificationIds = Allure.step("1. Seed tenant, user, actor, dan dua notifikasi unread", () -> {
            seedTenantIfMissing(tenantId);
            seedUser(tenantId, recipientId, WorkspaceRole.MEMBER, recipientEmail);
            seedUser(tenantId, actorId, WorkspaceRole.MEMBER, actorEmail);
            UUID first = seedNotification(tenantId, recipientId, actorId, NotificationType.MENTION, "First reminder");
            UUID second = seedNotification(tenantId, recipientId, actorId, NotificationType.ASSIGNED,
                "Second assignment");
            return new UUID[]{first, second};
        });

        String token = Allure.step("2. Login sebagai penerima notifikasi", () -> login(recipientEmail));

        Allure.step("3. Ambil daftar inbox dan verifikasi meta unread", () -> mockMvc.perform(get("/api/v1/inbox")
            .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200))
            .andExpect(jsonPath("$.data.length()").value(2))
            .andExpect(jsonPath("$.meta.unreadCount").value(2)));

        Allure.step("4. Tandai satu notifikasi sebagai read",
            () -> mockMvc.perform(patch("/api/v1/inbox/" + notificationIds[0])
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"read\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.read").value(true)));

        Allure.step("5. Tandai semua notifikasi sebagai read", () -> mockMvc.perform(post("/api/v1/inbox/read-all")
            .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.updatedCount").value(1)));

        Allure.step("6. Verifikasi tidak ada notifikasi unread tersisa", () -> {
            mockMvc.perform(get("/api/v1/inbox")
                .header("Authorization", "Bearer " + token)
                .param("unreadOnly", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0))
                .andExpect(jsonPath("$.meta.unreadCount").value(0));

            for (UUID notificationId : notificationIds) {
                Boolean read = jdbcTemplate.queryForObject(
                    "SELECT read_at IS NOT NULL FROM proms.notifications WHERE id = ?",
                    Boolean.class,
                    notificationId);
                assertThat(read).isTrue();
            }
        });
    }

    @Test
    @DisplayName("GIVEN dua approval untuk owner WHEN approve dan reject THEN keputusan tersimpan")
    void shouldApproveAndRejectApprovalNotifications() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        String recipientEmail = "approver-e2e-" + recipientId + "@hyperdata.co.id";
        String actorEmail = "approval-actor-e2e-" + actorId + "@hyperdata.co.id";

        UUID[] notificationIds = Allure.step("1. Seed tenant, owner, actor, dan dua approval", () -> {
            seedTenantIfMissing(tenantId);
            seedUser(tenantId, recipientId, WorkspaceRole.OWNER, recipientEmail);
            seedUser(tenantId, actorId, WorkspaceRole.MEMBER, actorEmail);
            UUID first = seedNotification(
                tenantId, recipientId, actorId,
                NotificationType.APPROVAL, ApprovalEntityType.EXPENSE, "Expense approval");
            UUID second = seedNotification(
                tenantId, recipientId, actorId,
                NotificationType.APPROVAL, ApprovalEntityType.EXPENSE, "Second expense approval");
            return new UUID[]{first, second};
        });

        String token = Allure.step("2. Login sebagai workspace owner", () -> login(recipientEmail));

        Allure.step("3. Verifikasi kedua approval dapat diputuskan", () -> mockMvc.perform(get("/api/v1/inbox")
            .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(2))
            .andExpect(jsonPath("$.data[0].approval.canDecide").value(true))
            .andExpect(jsonPath("$.data[1].approval.canDecide").value(true)));

        Allure.step("4. Approve approval pertama", () -> mockMvc.perform(
            post("/api/v1/inbox/" + notificationIds[0] + "/decision")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("decision", NotificationDecision.APPROVED))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(notificationIds[0].toString()))
            .andExpect(jsonPath("$.data.approval.decision").value(NotificationDecision.APPROVED))
            .andExpect(jsonPath("$.data.read").value(true)));

        Allure.step("5. Reject approval kedua dengan alasan", () -> mockMvc.perform(
            post("/api/v1/inbox/" + notificationIds[1] + "/decision")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "decision", NotificationDecision.REJECTED,
                    "reason", "Budget exceeds limit"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.approval.decision").value(NotificationDecision.REJECTED))
            .andExpect(jsonPath("$.data.approval.decisionReason").value("Budget exceeds limit")));

        Allure.step("6. Verifikasi keputusan tersimpan di database", () -> {
            assertDecision(notificationIds[0], NotificationDecision.APPROVED);
            assertDecision(notificationIds[1], NotificationDecision.REJECTED);
        });
    }

    @Test
    @DisplayName("GIVEN notifikasi tenant A WHEN user tenant B mengakses via PATCH atau decision THEN 404")
    void shouldReturnNotFoundForCrossTenantNotification() throws Exception {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        UUID recipientA = UUID.randomUUID();
        UUID actorA = UUID.randomUUID();
        UUID outsiderB = UUID.randomUUID();
        String recipientEmail = "inbox-tenant-a-" + recipientA + "@hyperdata.co.id";
        String actorEmail = "actor-tenant-a-" + actorA + "@hyperdata.co.id";
        String outsiderEmail = "outsider-tenant-b-" + outsiderB + "@hyperdata.co.id";

        UUID notificationId = Allure.step("1. Seed tenant A, tenant B, actor, dan approval", () -> {
            seedTenantIfMissing(tenantA);
            seedTenantIfMissing(tenantB);
            seedUser(tenantA, recipientA, WorkspaceRole.OWNER, recipientEmail);
            seedUser(tenantA, actorA, WorkspaceRole.MEMBER, actorEmail);
            seedUser(tenantB, outsiderB, WorkspaceRole.MEMBER, outsiderEmail);
            return seedNotification(
                tenantA, recipientA, actorA,
                NotificationType.APPROVAL, ApprovalEntityType.EXPENSE, "Cross tenant approval");
        });

        String outsiderToken = Allure.step("2. Login sebagai user tenant B", () -> login(outsiderEmail));

        Allure.step("3. PATCH lintas tenant ditolak 404", () -> mockMvc.perform(patch("/api/v1/inbox/" + notificationId)
            .header("Authorization", "Bearer " + outsiderToken)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"read\":true}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.statusCode").value(404)));

        Allure.step("4. Decision lintas tenant ditolak 404", () -> mockMvc.perform(
            post("/api/v1/inbox/" + notificationId + "/decision")
                .header("Authorization", "Bearer " + outsiderToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("decision", NotificationDecision.APPROVED))))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.statusCode").value(404)));

        Allure.step("5. Verifikasi notifikasi tidak berubah", () -> assertDecision(notificationId, null));
    }

    @Test
    @DisplayName("GIVEN notifikasi milik user lain dalam tenant sama WHEN diakses THEN 404")
    void shouldReturnNotFoundForSameTenantNonRecipient() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();
        UUID otherUserId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        String recipientEmail = "recipient-e2e-" + recipientId + "@hyperdata.co.id";
        String otherEmail = "other-user-e2e-" + otherUserId + "@hyperdata.co.id";
        String actorEmail = "actor-same-tenant-e2e-" + actorId + "@hyperdata.co.id";

        UUID notificationId = Allure.step("1. Seed tenant, penerima, user lain, dan actor", () -> {
            seedTenantIfMissing(tenantId);
            seedUser(tenantId, recipientId, WorkspaceRole.OWNER, recipientEmail);
            seedUser(tenantId, otherUserId, WorkspaceRole.MEMBER, otherEmail);
            seedUser(tenantId, actorId, WorkspaceRole.MEMBER, actorEmail);
            return seedNotification(
                tenantId, recipientId, actorId,
                NotificationType.APPROVAL, ApprovalEntityType.EXPENSE, "Same tenant approval");
        });

        String otherToken = Allure.step("2. Login sebagai user bukan penerima", () -> login(otherEmail));

        Allure.step("3. PATCH bukan penerima ditolak 404",
            () -> mockMvc.perform(patch("/api/v1/inbox/" + notificationId)
                .header("Authorization", "Bearer " + otherToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"read\":true}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.statusCode").value(404)));

        Allure.step("4. Decision bukan penerima ditolak 404", () -> mockMvc.perform(
            post("/api/v1/inbox/" + notificationId + "/decision")
                .header("Authorization", "Bearer " + otherToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("decision", NotificationDecision.APPROVED))))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.statusCode").value(404)));

        Allure.step("5. Verifikasi notifikasi tidak berubah", () -> assertDecision(notificationId, null));
    }

    private void seedTenantIfMissing(UUID tenantId) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM platform.tenants WHERE id = ?",
            Integer.class,
            tenantId);
        if (count == null || count == 0) {
            jdbcTemplate.update(
                "INSERT INTO platform.tenants (id, slug, name) VALUES (?, ?, ?)",
                tenantId,
                "tenant-" + tenantId,
                "Inbox E2E " + tenantId);
        }
    }

    private void seedUser(UUID tenantId, UUID userId, String role, String email) {
        jdbcTemplate.update(
            "INSERT INTO platform.users (id, idp_subject, email, full_name, password) VALUES (?, ?, ?, ?, ?)",
            userId,
            "sub-" + userId,
            email,
            "User E2E " + userId,
            passwordEncoder.encode(RAW_PASSWORD));
        jdbcTemplate.update(
            "INSERT INTO platform.tenant_members (tenant_id, user_id, role) VALUES (?, ?, ?)",
            tenantId,
            userId,
            role);
    }

    private UUID seedNotification(UUID tenantId, UUID recipientId, UUID actorId, String type, String text)
        throws Exception {
        return seedNotification(tenantId, recipientId, actorId, type, type, text);
    }

    private UUID seedNotification(
        UUID tenantId,
        UUID recipientId,
        UUID actorId,
        String type,
        String entityType,
        String text) throws Exception {
        UUID notificationId = UUID.randomUUID();
        String payload = objectMapper.writeValueAsString(Map.of("text", text));
        jdbcTemplate.update("""
            INSERT INTO proms.notifications
                (id, tenant_id, recipient_id, actor_id, type, entity_type, entity_id, payload, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), now())
            """, notificationId, tenantId, recipientId, actorId, type, entityType, notificationId, payload);
        return notificationId;
    }

    private void assertDecision(UUID notificationId, String expected) {
        String decision = jdbcTemplate.queryForObject(
            "SELECT decision FROM proms.notifications WHERE id = ?",
            String.class,
            notificationId);
        assertThat(decision).isEqualTo(expected);
    }

    private String login(String email) throws Exception {
        String responseBody = mockMvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(new LoginRequest(email, RAW_PASSWORD))))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
        return objectMapper.readTree(responseBody).path("data").path("token").asText();
    }
}
