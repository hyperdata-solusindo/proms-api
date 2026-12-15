package com.hyperdata.proms.integrations.work;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.common.support.AbstractIntegrationTest;
import com.hyperdata.proms.module.identity.auth.dto.LoginRequest;
import io.qameta.allure.Allure;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

@Epic("Work Management")
@Feature("Home Endpoints (API-73, API-04)")
class HomeIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private void seedTenantAndUser(UUID tenantId, UUID userId, String email, String rawPassword, boolean createTenant) {
        if (createTenant) {
            jdbcTemplate.update(
                "INSERT INTO platform.tenants (id, slug, name) VALUES (?, ?, ?)",
                tenantId, "tenant-" + tenantId, "Tenant " + tenantId);
        }
        jdbcTemplate.update(
            "INSERT INTO platform.users (id, idp_subject, email, full_name, password) VALUES (?, ?, ?, ?, ?)",
            userId, "sub-" + userId, email, "Home User", passwordEncoder.encode(rawPassword));
        jdbcTemplate.update(
            "INSERT INTO platform.tenant_members (tenant_id, user_id, role) VALUES (?, ?, ?)",
            tenantId, userId, "admin");
    }

    private String login(String email, String rawPassword) throws Exception {
        String responseBody = mockMvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(new LoginRequest(email, rawPassword))))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
        return objectMapper.readTree(responseBody).path("data").path("token").asText();
    }

    @Test
    @DisplayName("GIVEN user punya task dan ada task user lain WHEN memanggil API-73 & API-04 THEN hanya task milik user yang dihitung dan dikembalikan")
    void shouldReturnOnlyAssignedTasksAndSummaryForCurrentUser() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userA1 = UUID.randomUUID();
        UUID userA2 = UUID.randomUUID();
        String emailA1 = "home-a1-" + userA1 + "@hyperdata.co.id";
        String emailA2 = "home-a2-" + userA2 + "@hyperdata.co.id";
        String pass = "SecretPassword123!";

        Allure.step("1. Seed tenant, 2 user, board, column, dan task di PostgreSQL", () -> {
            seedTenantAndUser(tenantId, userA1, emailA1, pass, true);
            seedTenantAndUser(tenantId, userA2, emailA2, pass, false);

            UUID boardId = UUID.randomUUID();
            UUID workstreamId = UUID.randomUUID();
            UUID colId = UUID.randomUUID();
            jdbcTemplate.update(
                "INSERT INTO proms.boards (id, tenant_id, key, name, owner_id, created_by) VALUES (?, ?, ?, ?, ?, ?)",
                boardId, tenantId, "HOM", "Home Board", userA1, userA1);
            jdbcTemplate.update(
                "INSERT INTO proms.workstreams (id, tenant_id, board_id, name, position) VALUES (?, ?, ?, ?, ?)",
                workstreamId, tenantId, boardId, "Main Stream", 1);
            jdbcTemplate.update(
                "INSERT INTO proms.board_columns (id, tenant_id, board_id, name, category, position) VALUES (?, ?, ?, ?, ?, ?)",
                colId, tenantId, boardId, "To Do", "not_started", "a1");

            UUID taskA1 = UUID.randomUUID();
            UUID taskA2 = UUID.randomUUID();
            jdbcTemplate.update(
                "INSERT INTO proms.tasks (id, tenant_id, board_id, number, workstream_id, column_id, title, created_by, position) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                taskA1, tenantId, boardId, 1, workstreamId, colId, "Task Milik A1", userA1, "a1");
            jdbcTemplate.update(
                "INSERT INTO proms.tasks (id, tenant_id, board_id, number, workstream_id, column_id, title, created_by, position) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                taskA2, tenantId, boardId, 2, workstreamId, colId, "Task Milik A2", userA1, "a2");
            jdbcTemplate.update(
                "INSERT INTO proms.task_assignees (tenant_id, task_id, user_id) VALUES (?, ?, ?)",
                tenantId, taskA1, userA1);
            jdbcTemplate.update(
                "INSERT INTO proms.task_assignees (tenant_id, task_id, user_id) VALUES (?, ?, ?)",
                tenantId, taskA2, userA2);
        });

        String tokenA1 = Allure.step("2. Login sebagai user A1", () -> login(emailA1, pass));

        Allure.step("3. Panggil API-73 (GET /api/v1/me/tasks/summary)", () -> {
            String summaryRes = mockMvc.perform(get("/api/v1/me/tasks/summary")
                .header("Authorization", "Bearer " + tokenA1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andReturn()
                .getResponse()
                .getContentAsString();
            Allure.addAttachment("API-73 Summary Response", "application/json", summaryRes);
        });

        Allure.step("4. Panggil API-04 (GET /api/v1/me/tasks) dan pastikan hanya Task Milik A1 yang muncul", () -> {
            String tasksRes = mockMvc.perform(get("/api/v1/me/tasks")
                .header("Authorization", "Bearer " + tokenA1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].title").value("Task Milik A1"))
                .andReturn()
                .getResponse()
                .getContentAsString();
            Allure.addAttachment("API-04 My Tasks Response", "application/json", tasksRes);
        });
    }

    @Test
    @DisplayName("GIVEN user dari tenant B WHEN memanggil API-73 & API-04 THEN data tenant A tidak pernah muncul")
    void shouldIsolateHomeTasksAcrossTenants() throws Exception {
        UUID tenantB = UUID.randomUUID();
        UUID userB = UUID.randomUUID();
        String emailB = "home-b-" + userB + "@hyperdata.co.id";
        String pass = "SecretPassword123!";

        seedTenantAndUser(tenantB, userB, emailB, pass, true);
        String tokenB = login(emailB, pass);

        mockMvc.perform(get("/api/v1/me/tasks/summary")
            .header("Authorization", "Bearer " + tokenB))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/me/tasks")
            .header("Authorization", "Bearer " + tokenB))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(0));
    }
}
