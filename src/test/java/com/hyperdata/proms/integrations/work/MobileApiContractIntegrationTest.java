package com.hyperdata.proms.integrations.work;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.common.support.AbstractIntegrationTest;
import com.hyperdata.proms.module.identity.auth.dto.LoginRequest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

@DisplayName("Mobile v1 API contract integration tests")
class MobileApiContractIntegrationTest extends AbstractIntegrationTest {

    private static final String RAW_PASSWORD = "SecretPassword123!";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @DisplayName("API-09 + API-28 + API-29: standup alias, focus save, history, point and outbox")
    void standupAliasAndFocusLifecycle() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String token = seedTenantUserAndLogin(tenantId, userId, "focus-e2e");

        mockMvc.perform(get("/api/v1/me/standup/today")
            .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.reportDate").exists());

        Instant startedAt = Instant.parse("2026-10-28T01:00:00Z");
        Instant endedAt = Instant.parse("2026-10-28T01:50:00Z");
        String createBody = objectMapper.writeValueAsString(Map.of(
            "startedAt", startedAt.toString(),
            "endedAt", endedAt.toString(),
            "taskId", UUID.randomUUID().toString()));

        String saveResponse = mockMvc.perform(post("/api/v1/focus-sessions")
            .header("Authorization", "Bearer " + token)
            .header("Idempotency-Key", "focus-" + UUID.randomUUID())
            .contentType(MediaType.APPLICATION_JSON)
            .content(createBody))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.durationSec").value(3000))
            .andExpect(jsonPath("$.data.durationMin").value(50))
            .andExpect(jsonPath("$.data.date").value("2026-10-28"))
            .andExpect(jsonPath("$.data.taskId").doesNotExist())
            .andReturn()
            .getResponse()
            .getContentAsString();
        String sessionId = objectMapper.readTree(saveResponse).path("data").path("id").asText();

        mockMvc.perform(get("/api/v1/focus-sessions")
            .header("Authorization", "Bearer " + token)
            .param("from", "2026-10-26")
            .param("to", "2026-11-01"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].id").value(sessionId))
            .andExpect(jsonPath("$.meta.summary.totalSec").value(3000))
            .andExpect(jsonPath("$.meta.summary.totalMin").value(50))
            .andExpect(jsonPath("$.meta.summary.capacityMin").value(2400))
            .andExpect(jsonPath("$.meta.summary.weekStart").value("2026-10-26"))
            .andExpect(jsonPath("$.meta.summary.weekEnd").value("2026-11-01"));

        Integer pointCount = jdbcTemplate.queryForObject(
            """
                SELECT COUNT(*) FROM proms.point_entries
                WHERE tenant_id = ? AND user_id = ? AND rule_code = 'BR-PT-30'
                  AND points = 1 AND policy_version = 1 AND task_id IS NULL
                """,
            Integer.class, tenantId, userId);
        assertThat(pointCount).isEqualTo(1);

        Integer outboxCount = jdbcTemplate.queryForObject(
            """
                SELECT COUNT(*) FROM proms.outbox_events
                WHERE tenant_id = ? AND event_type = 'FocusSessionCompleted' AND aggregate_id = ?
                """,
            Integer.class, tenantId, UUID.fromString(sessionId));
        assertThat(outboxCount).isEqualTo(1);

        String invalidBody = objectMapper.writeValueAsString(Map.of(
            "startedAt", startedAt.toString(),
            "endedAt", startedAt.plusSeconds(30).toString()));
        mockMvc.perform(post("/api/v1/focus-sessions")
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content(invalidBody))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.error.code").value("BR-FC-01"))
            .andExpect(jsonPath("$.error.fields[0].field").value("endedAt"));
    }

    @Test
    @DisplayName("API-27: exact task key and FTS results respect accessible boards")
    void globalSearch() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String token = seedTenantUserAndLogin(tenantId, userId, "search-e2e");

        UUID boardId = UUID.randomUUID();
        jdbcTemplate.update(
            "INSERT INTO proms.boards (id, tenant_id, key, name, owner_id) VALUES (?, ?, ?, ?, ?)",
            boardId, tenantId, "NB", "Nusa Bioscience", userId);
        UUID workstreamId = UUID.randomUUID();
        UUID columnId = UUID.randomUUID();
        jdbcTemplate.update(
            "INSERT INTO proms.workstreams (id, tenant_id, board_id, name, position) VALUES (?, ?, ?, ?, ?)",
            workstreamId, tenantId, boardId, "Main", 1);
        jdbcTemplate.update(
            """
                INSERT INTO proms.board_columns (id, tenant_id, board_id, name, category, position)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
            columnId, tenantId, boardId, "To Do", "not_started", "a1");
        UUID taskId = UUID.randomUUID();
        jdbcTemplate.update(
            """
                INSERT INTO proms.tasks (id, tenant_id, board_id, number, workstream_id, column_id, title)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
            taskId, tenantId, boardId, 12, workstreamId, columnId, "Integrasi sensor suhu");

        mockMvc.perform(get("/api/v1/search")
            .header("Authorization", "Bearer " + token)
            .param("q", "NB-12"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.exactTask.id").value(taskId.toString()))
            .andExpect(jsonPath("$.data.exactTask.key").value("NB-12"));

        mockMvc.perform(get("/api/v1/search")
            .header("Authorization", "Bearer " + token)
            .param("q", "sensor")
            .param("types", "task"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.exactTask").doesNotExist())
            .andExpect(jsonPath("$.data.results[0].type").value("task"))
            .andExpect(jsonPath("$.data.results[0].id").value(taskId.toString()));

        mockMvc.perform(get("/api/v1/search")
            .header("Authorization", "Bearer " + token)
            .param("q", "Nusa")
            .param("types", "board"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.results[0].type").value("board"));
    }

    @Test
    @DisplayName("API-58: add member enforces tenant isolation, active membership and duplicate")
    void addChannelMember() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID callerId = UUID.randomUUID();
        String token = seedTenantUserAndLogin(tenantId, callerId, "member-e2e");
        UUID targetId = seedActiveUser(tenantId, "target-" + UUID.randomUUID());

        UUID channelId = seedChannelWithMember(tenantId, callerId);
        String requestBody = objectMapper.writeValueAsString(Map.of("userId", targetId.toString()));

        mockMvc.perform(post("/api/v1/chat/channels/{channelId}/members", channelId)
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content(requestBody))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200));

        mockMvc.perform(post("/api/v1/chat/channels/{channelId}/members", channelId)
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content(requestBody))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.error.code").value("DUPLICATE_RESOURCE"));

        UUID foreignTenantId = UUID.randomUUID();
        String foreignToken = seedTenantUserAndLogin(foreignTenantId, UUID.randomUUID(), "foreign-e2e");
        UUID foreignChannelId = seedChannelWithMember(foreignTenantId, callerId);
        mockMvc.perform(post("/api/v1/chat/channels/{channelId}/members", foreignChannelId)
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content(requestBody))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));

        UUID foreignTargetId = seedActiveUser(foreignTenantId, "foreign-target-" + UUID.randomUUID());
        mockMvc.perform(post("/api/v1/chat/channels/{channelId}/members", channelId)
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("userId", foreignTargetId.toString()))))
            .andExpect(status().isNotFound());

        assertThat(foreignToken).isNotBlank();
    }

    @Test
    @DisplayName("API-45: broadcasting auth returns raw Pusher signature and rejects foreign channels")
    void broadcastingAuth() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String token = seedTenantUserAndLogin(tenantId, userId, "realtime-e2e");

        String socketId = "123456.7890123";
        String channelName = "private-tenant." + tenantId + ".user." + userId;
        String response = mockMvc.perform(post("/api/v1/broadcasting/auth")
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .param("socket_id", socketId)
            .param("channel_name", channelName))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

        JsonNode body = objectMapper.readTree(response);
        assertThat(body.has("statusCode")).isFalse();
        assertThat(body.path("auth").asText())
            .isEqualTo("proms-local-key:" + expectedSignature(socketId, channelName));

        mockMvc.perform(post("/api/v1/broadcasting/auth")
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .param("socket_id", socketId)
            .param("channel_name", "private-tenant." + UUID.randomUUID() + ".user." + userId))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    private String seedTenantUserAndLogin(UUID tenantId, UUID userId, String prefix) throws Exception {
        String email = prefix + "-" + userId + "@hyperdata.co.id";
        jdbcTemplate.update(
            "INSERT INTO platform.tenants (id, slug, name) VALUES (?, ?, ?)",
            tenantId, "tenant-" + tenantId, "Tenant " + tenantId);
        jdbcTemplate.update(
            """
                INSERT INTO platform.users (id, idp_subject, email, full_name, password)
                VALUES (?, ?, ?, ?, ?)
                """,
            userId, "sub-" + userId, email, "Mobile User", passwordEncoder.encode(RAW_PASSWORD));
        jdbcTemplate.update(
            "INSERT INTO platform.tenant_members (tenant_id, user_id, role) VALUES (?, ?, ?)",
            tenantId, userId, "admin");

        String response = mockMvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(new LoginRequest(email, RAW_PASSWORD))))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
    }

    private UUID seedActiveUser(UUID tenantId, String prefix) {
        UUID userId = UUID.randomUUID();
        String email = prefix + "@hyperdata.co.id";
        jdbcTemplate.update(
            """
                INSERT INTO platform.users (id, idp_subject, email, full_name, password)
                VALUES (?, ?, ?, ?, ?)
                """,
            userId, "sub-" + userId, email, "Target User", passwordEncoder.encode(RAW_PASSWORD));
        jdbcTemplate.update(
            "INSERT INTO platform.tenant_members (tenant_id, user_id, role) VALUES (?, ?, ?)",
            tenantId, userId, "member");
        return userId;
    }

    private UUID seedChannelWithMember(UUID tenantId, UUID memberId) {
        UUID channelId = UUID.randomUUID();
        jdbcTemplate.update(
            """
                INSERT INTO proms.chat_channels (id, tenant_id, name, slug, created_by)
                VALUES (?, ?, ?, ?, ?)
                """,
            channelId, tenantId, "general-" + channelId, "general-" + channelId, memberId);
        jdbcTemplate.update(
            """
                INSERT INTO proms.chat_channel_members (id, tenant_id, channel_id, user_id, role)
                VALUES (?, ?, ?, ?, ?)
                """,
            UUID.randomUUID(), tenantId, channelId, memberId, "creator");
        return channelId;
    }

    private String expectedSignature(String socketId, String channelName) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        String secret = "proms-local-secret";
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of()
            .formatHex(
                mac.doFinal((socketId + ":" + channelName).getBytes(StandardCharsets.UTF_8)));
    }
}
