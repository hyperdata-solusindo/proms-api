package com.hyperdata.proms.integrations.work;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.common.support.AbstractIntegrationTest;
import com.hyperdata.proms.module.identity.auth.dto.LoginRequest;
import io.qameta.allure.Allure;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;

@Epic("Work Management")
@Feature("Task, Comment & Attachment")
class TaskIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String seedUserAndLogin(UUID tenantId, UUID userId) throws Exception {
        String email = "task-e2e-" + userId + "@hyperdata.co.id";
        String pass = "SecretPassword123!";

        jdbcTemplate.update(
            "INSERT INTO platform.tenants (id, slug, name) VALUES (?, ?, ?)",
            tenantId, "tenant-" + tenantId, "Tenant " + tenantId);
        jdbcTemplate.update(
            "INSERT INTO platform.users (id, idp_subject, email, full_name, password) VALUES (?, ?, ?, ?, ?)",
            userId, "sub-" + userId, email, "Task User", passwordEncoder.encode(pass));
        jdbcTemplate.update(
            "INSERT INTO platform.tenant_members (tenant_id, user_id, role) VALUES (?, ?, ?)",
            tenantId, userId, "admin");

        String res = mockMvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(new LoginRequest(email, pass))))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
        return objectMapper.readTree(res).path("data").path("token").asText();
    }

    private UUID[] seedBoardAndColumn(UUID tenantId, UUID userId, String token) throws Exception {
        String boardRes = mockMvc.perform(post("/api/v1/boards")
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("name", "Task Board", "key", "TSK"))))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
        UUID boardId = UUID.fromString(objectMapper.readTree(boardRes).path("data").path("id").asText());
        UUID workstreamId = UUID.randomUUID();
        UUID colId = UUID.randomUUID();
        jdbcTemplate.update(
            "INSERT INTO proms.workstreams (id, tenant_id, board_id, name, position) VALUES (?, ?, ?, ?, ?)",
            workstreamId, tenantId, boardId, "Main Stream", 1);
        jdbcTemplate.update(
            "INSERT INTO proms.board_columns (id, tenant_id, board_id, name, category, position) VALUES (?, ?, ?, ?, ?, ?)",
            colId, tenantId, boardId, "To Do", "not_started", "a1");
        return new UUID[]{boardId, workstreamId, colId};
    }

    @Test
    @DisplayName("GIVEN board & column tersedia WHEN create, update (If-Match), comment, dan upload attachment THEN seluruh alur berhasil")
    void shouldCompleteTaskCommentAndAttachmentFlow() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String token = Allure.step("1. Seed tenant, user, dan login", () -> seedUserAndLogin(tenantId, userId));
        UUID[] refs = Allure.step("2. Seed board, workstream, dan column",
            () -> seedBoardAndColumn(tenantId, userId, token));

        JsonNode taskData = Allure.step("3. Buat task baru (POST /api/v1/tasks)", () -> {
            String body = objectMapper.writeValueAsString(Map.of(
                "boardId", refs[0],
                "workstreamId", refs[1],
                "columnId", refs[2],
                "title", "Implementasi Task E2E",
                "customValues", Map.of()));
            String res = mockMvc.perform(post("/api/v1/tasks")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.title").value("Implementasi Task E2E"))
                .andReturn()
                .getResponse()
                .getContentAsString();
            Allure.addAttachment("Create Task Response", "application/json", res);
            return objectMapper.readTree(res).path("data");
        });

        String taskId = taskData.path("id").asText();
        String taskVersion = taskData.path("version").asText();

        Allure.step("4. Update task dengan If-Match stale -> 409, lalu If-Match valid -> 200", () -> {
            String patchBody = objectMapper.writeValueAsString(Map.of("title", "Implementasi Task E2E Updated"));
            mockMvc.perform(patch("/api/v1/tasks/{taskId}", taskId)
                .header("Authorization", "Bearer " + token)
                .header("If-Match", "1970-01-01T00:00:00Z")
                .contentType(MediaType.APPLICATION_JSON)
                .content(patchBody))
                .andExpect(status().isConflict());

            String updateRes = mockMvc.perform(patch("/api/v1/tasks/{taskId}", taskId)
                .header("Authorization", "Bearer " + token)
                .header("If-Match", taskVersion)
                .contentType(MediaType.APPLICATION_JSON)
                .content(patchBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Implementasi Task E2E Updated"))
                .andReturn()
                .getResponse()
                .getContentAsString();
            Allure.addAttachment("Update Task Response", "application/json", updateRes);
        });

        String commentId = Allure.step("5. Tambah komentar pada task (POST /api/v1/tasks/{id}/comments)", () -> {
            String commentBody = objectMapper.writeValueAsString(Map.of(
                "body", Map.of("type", "doc", "content", java.util.List.of(
                    Map.of("type", "paragraph", "content", java.util.List.of(
                        Map.of("type", "text", "text", "Komentar E2E pertama")))))));
            String res = mockMvc.perform(post("/api/v1/tasks/{taskId}/comments", taskId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(commentBody))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
            Allure.addAttachment("Create Comment Response", "application/json", res);
            return objectMapper.readTree(res).path("data").path("id").asText();
        });

        Allure.step("6. Upload & list attachment pada task", () -> {
            MockMultipartFile file = new MockMultipartFile(
                "file", "spec.txt", MediaType.TEXT_PLAIN_VALUE, "hello proms".getBytes(StandardCharsets.UTF_8));
            String uploadRes = mockMvc.perform(multipart("/api/v1/tasks/{taskId}/attachments", taskId)
                .file(file)
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
            Allure.addAttachment("Upload Attachment Response", "application/json", uploadRes);

            mockMvc.perform(get("/api/v1/tasks/{taskId}/attachments", taskId)
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        });

        Allure.step("7. Ambil daftar komentar (GET /api/v1/tasks/{id}/comments)", () -> {
            String commentsRes = mockMvc.perform(get("/api/v1/tasks/{taskId}/comments", taskId)
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(commentId))
                .andReturn()
                .getResponse()
                .getContentAsString();
            Allure.addAttachment("Comments List Response", "application/json", commentsRes);
        });
    }

    @Test
    @DisplayName("GIVEN task milik tenant A WHEN diakses user tenant B THEN mengembalikan HTTP 404 (IDOR defense)")
    void shouldReturn404WhenCrossTenantTaskAccess() throws Exception {
        UUID tenantA = UUID.randomUUID();
        UUID userA = UUID.randomUUID();
        String tokenA = seedUserAndLogin(tenantA, userA);
        UUID[] refs = seedBoardAndColumn(tenantA, userA, tokenA);

        String createRes = mockMvc.perform(post("/api/v1/tasks")
            .header("Authorization", "Bearer " + tokenA)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of(
                "boardId", refs[0],
                "workstreamId", refs[1],
                "columnId", refs[2],
                "title", "Task Rahasia Tenant A",
                "customValues", Map.of()))))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
        String taskId = objectMapper.readTree(createRes).path("data").path("id").asText();

        String tokenB = seedUserAndLogin(UUID.randomUUID(), UUID.randomUUID());
        mockMvc.perform(get("/api/v1/tasks/{taskId}", taskId)
            .header("Authorization", "Bearer " + tokenB))
            .andExpect(status().isNotFound());
    }
}
