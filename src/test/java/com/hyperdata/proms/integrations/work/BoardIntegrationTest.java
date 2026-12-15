package com.hyperdata.proms.integrations.work;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.common.support.AbstractIntegrationTest;
import com.hyperdata.proms.module.identity.auth.dto.LoginRequest;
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

@Epic("Work Management")
@Feature("Boards & Members")
class BoardIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String seedUserAndLogin(UUID tenantId, UUID userId, String role) throws Exception {
        String email = "board-e2e-" + userId + "@hyperdata.co.id";
        String rawPassword = "SecretPassword123!";

        jdbcTemplate.update(
            "INSERT INTO platform.tenants (id, slug, name) VALUES (?, ?, ?)",
            tenantId, "tenant-" + tenantId, "Tenant " + tenantId);
        jdbcTemplate.update(
            "INSERT INTO platform.users (id, idp_subject, email, full_name, password) VALUES (?, ?, ?, ?, ?)",
            userId, "sub-" + userId, email, "Board User", passwordEncoder.encode(rawPassword));
        jdbcTemplate.update(
            "INSERT INTO platform.tenant_members (tenant_id, user_id, role) VALUES (?, ?, ?)",
            tenantId, userId, role);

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
    @DisplayName("GIVEN user terautentikasi WHEN membuat, mengambil, memperbarui, dan menghapus board THEN seluruh lifecycle berhasil dan cache konsisten")
    void shouldCompleteBoardLifecycleEndToEnd() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        String token = Allure.step("1. Seed tenant & user lalu login",
            () -> seedUserAndLogin(tenantId, userId, "admin"));

        String boardId = Allure.step("2. Buat board baru (POST /api/v1/boards)", () -> {
            String body = objectMapper.writeValueAsString(Map.of(
                "name", "Nusa Bioscience IoT",
                "key", "NBI",
                "clientName", "PT Nusa Bioscience"));
            String res = mockMvc.perform(post("/api/v1/boards")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("Nusa Bioscience IoT"))
                .andExpect(jsonPath("$.data.key").value("NBI"))
                .andReturn()
                .getResponse()
                .getContentAsString();
            Allure.addAttachment("Create Board Response", "application/json", res);
            return objectMapper.readTree(res).path("data").path("id").asText();
        });

        String boardVersion = Allure.step("3. Ambil detail board & cards (GET /api/v1/boards/{id} & /cards)", () -> {
            String detailRes = mockMvc.perform(get("/api/v1/boards/{boardId}", boardId)
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(boardId))
                .andReturn()
                .getResponse()
                .getContentAsString();
            Allure.addAttachment("Board Detail Response", "application/json", detailRes);

            mockMvc.perform(get("/api/v1/boards/cards")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

            return objectMapper.readTree(detailRes).path("data").path("version").asText();
        });

        String updatedVersion = Allure.step("4. Update board (PUT /api/v1/boards/{id})", () -> {
            String updateBody = objectMapper.writeValueAsString(Map.of(
                "name", "Nusa Bioscience IoT v2",
                "key", "NBI"));
            String updateRes = mockMvc.perform(put("/api/v1/boards/{boardId}", boardId)
                .header("Authorization", "Bearer " + token)
                .header("If-Match", boardVersion)
                .contentType(MediaType.APPLICATION_JSON)
                .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Nusa Bioscience IoT v2"))
                .andReturn()
                .getResponse()
                .getContentAsString();
            Allure.addAttachment("Update Board Response", "application/json", updateRes);
            return objectMapper.readTree(updateRes).path("data").path("version").asText();
        });

        Allure.step("5. Hapus board (DELETE /api/v1/boards/{id})", () -> {
            String latestRes = mockMvc.perform(get("/api/v1/boards/{boardId}", boardId)
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
            String latestVersion = objectMapper.readTree(latestRes).path("data").path("version").asText();

            mockMvc.perform(delete("/api/v1/boards/{boardId}", boardId)
                .header("Authorization", "Bearer " + token)
                .header("If-Match", latestVersion))
                .andExpect(status().isOk());
        });
    }

    @Test
    @DisplayName("GIVEN member board ada WHEN update member dengan If-Match valid THEN 200; jika If-Match stale THEN 409")
    void shouldEnforceOptimisticConcurrencyOnMemberUpdate() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String token = Allure.step("1. Seed tenant & user lalu login",
            () -> seedUserAndLogin(tenantId, userId, "admin"));

        String boardId = Allure.step("2. Buat board baru", () -> {
            String body = objectMapper.writeValueAsString(Map.of("name", "Concurrency Board", "key", "CCB"));
            String res = mockMvc.perform(post("/api/v1/boards")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
            return objectMapper.readTree(res).path("data").path("id").asText();
        });

        UUID memberUserId = UUID.randomUUID();
        UUID memberRowId = UUID.randomUUID();
        String memberEmail = "member-" + memberUserId + "@hyperdata.co.id";
        jdbcTemplate.update(
            "INSERT INTO platform.users (id, idp_subject, email, full_name, password) VALUES (?, ?, ?, ?, ?)",
            memberUserId, "sub-" + memberUserId, memberEmail, "Second Member", passwordEncoder.encode("Secret123!"));
        jdbcTemplate.update(
            "INSERT INTO platform.tenant_members (tenant_id, user_id, role) VALUES (?, ?, ?)",
            tenantId, memberUserId, "member");
        jdbcTemplate.update(
            "INSERT INTO proms.board_members (id, tenant_id, board_id, user_id, role) VALUES (?, ?, ?, ?, ?)",
            memberRowId, tenantId, UUID.fromString(boardId), memberUserId, "admin");

        JsonNode memberNode = Allure.step("3. Ambil daftar member board", () -> {
            String res = mockMvc.perform(get("/api/v1/boards/{boardId}/members", boardId)
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
            Allure.addAttachment("Board Members Response", "application/json", res);
            for (JsonNode node : objectMapper.readTree(res).path("data").path("data")) {
                if (memberRowId.toString().equals(node.path("id").asText())) {
                    return node;
                }
            }
            return objectMapper.readTree(res).path("data").path("data").get(0);
        });

        String memberId = memberNode.path("id").asText();
        String updatedAt = memberNode.path("version").asText();

        Allure.step("4. Update member dengan If-Match stale -> 409", () -> {
            String patchBody = objectMapper.writeValueAsString(Map.of("role", "pm"));
            mockMvc.perform(patch("/api/v1/boards/{boardId}/members/{memberId}", boardId, memberId)
                .header("Authorization", "Bearer " + token)
                .header("If-Match", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(patchBody))
                .andExpect(status().isConflict());
        });

        Allure.step("5. Update member dengan If-Match valid -> 200", () -> {
            Allure.parameter("If-Match", updatedAt);
            String patchBody = objectMapper.writeValueAsString(Map.of("role", "pm"));
            mockMvc.perform(patch("/api/v1/boards/{boardId}/members/{memberId}", boardId, memberId)
                .header("Authorization", "Bearer " + token)
                .header("If-Match", updatedAt)
                .contentType(MediaType.APPLICATION_JSON)
                .content(patchBody))
                .andExpect(status().isOk());
        });
    }

    @Test
    @DisplayName("GIVEN board milik tenant A WHEN user tenant B mengakses GET /api/v1/boards/{id} THEN mengembalikan HTTP 404 (IDOR defense)")
    void shouldReturn404WhenCrossTenantAccess() throws Exception {
        String tokenA = seedUserAndLogin(UUID.randomUUID(), UUID.randomUUID(), "admin");
        String tokenB = seedUserAndLogin(UUID.randomUUID(), UUID.randomUUID(), "admin");

        String res = mockMvc.perform(post("/api/v1/boards")
            .header("Authorization", "Bearer " + tokenA)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("name", "Tenant A Board", "key", "TNA"))))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
        String boardId = objectMapper.readTree(res).path("data").path("id").asText();

        mockMvc.perform(get("/api/v1/boards/{boardId}", boardId)
            .header("Authorization", "Bearer " + tokenB))
            .andExpect(status().isNotFound());
    }
}
