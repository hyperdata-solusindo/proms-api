package com.hyperdata.proms.integrations.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.common.support.AbstractIntegrationTest;
import com.hyperdata.proms.module.identity.auth.dto.LoginRequest;
import com.hyperdata.proms.module.workspace.member.constant.WorkspaceRole;
import io.qameta.allure.Allure;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

@Epic("Workspace")
@Feature("Member Directory (API-43)")
class WorkspaceIntegrationTest extends AbstractIntegrationTest {

    private static final String RAW_PASSWORD = "SecretPassword123!";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @DisplayName("GIVEN user Tenant A WHEN GET direktori tanpa dan dengan filter THEN hanya anggota aktif Tenant A")
    void shouldReturnOnlyActiveTenantAMembers() throws Exception {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        UUID ownerA = UUID.randomUUID();
        UUID alphaA = UUID.randomUUID();
        UUID inactiveA = UUID.randomUUID();
        UUID ownerB = UUID.randomUUID();
        UUID betaB = UUID.randomUUID();
        String ownerAEmail = "directory-a-owner-" + ownerA + "@hyperdata.co.id";
        String alphaAEmail = "directory-a-alpha-" + alphaA + "@hyperdata.co.id";
        String inactiveAEmail = "directory-a-inactive-" + inactiveA + "@hyperdata.co.id";
        String ownerBEmail = "directory-b-owner-" + ownerB + "@hyperdata.co.id";
        String betaBEmail = "directory-b-beta-" + betaB + "@hyperdata.co.id";

        Allure.step("1. Seed tenant A/B dan anggota aktif serta non-aktif", () -> {
            seedTenant(tenantA);
            seedTenant(tenantB);
            seedUser(tenantA, ownerA, WorkspaceRole.OWNER, "Owner A", ownerAEmail, true);
            seedUser(tenantA, alphaA, WorkspaceRole.MEMBER, "Alpha A Member", alphaAEmail, true);
            seedUser(tenantA, inactiveA, WorkspaceRole.MEMBER, "Inactive A Member", inactiveAEmail, false);
            seedUser(tenantB, ownerB, WorkspaceRole.OWNER, "Owner B", ownerBEmail, true);
            seedUser(tenantB, betaB, WorkspaceRole.MEMBER, "Beta B Member", betaBEmail, true);
        });

        String tokenA = Allure.step("2. Login sebagai owner Tenant A", () -> login(ownerAEmail));

        Allure.step("3. Tanpa filter, kembalikan hanya anggota aktif Tenant A", () -> {
            JsonNode data = directoryData(tokenA, null);
            assertThat(data.path("totalElements").asLong()).isEqualTo(2);
            assertThat(emailsOf(data))
                .containsExactlyInAnyOrder(ownerAEmail, alphaAEmail)
                .doesNotContain(inactiveAEmail, ownerBEmail, betaBEmail);
        });

        Allure.step("4. Filter q=Alpha, kembalikan hanya anggota Tenant A yang cocok", () -> {
            JsonNode data = directoryData(tokenA, "Alpha");
            assertThat(data.path("totalElements").asLong()).isEqualTo(1);
            assertThat(emailsOf(data)).containsExactly(alphaAEmail);
        });
    }

    @Test
    @DisplayName("GIVEN user Tenant B WHEN GET direktori THEN anggota Tenant A tidak pernah muncul")
    void shouldNeverReturnTenantAMembersToTenantBUser() throws Exception {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        UUID ownerA = UUID.randomUUID();
        UUID alphaA = UUID.randomUUID();
        UUID ownerB = UUID.randomUUID();
        UUID betaB = UUID.randomUUID();
        String ownerAEmail = "cross-a-owner-" + ownerA + "@hyperdata.co.id";
        String alphaAEmail = "cross-a-alpha-" + alphaA + "@hyperdata.co.id";
        String ownerBEmail = "cross-b-owner-" + ownerB + "@hyperdata.co.id";
        String betaBEmail = "cross-b-beta-" + betaB + "@hyperdata.co.id";

        Allure.step("1. Seed tenant A/B dan anggota aktif masing-masing", () -> {
            seedTenant(tenantA);
            seedTenant(tenantB);
            seedUser(tenantA, ownerA, WorkspaceRole.OWNER, "Owner A", ownerAEmail, true);
            seedUser(tenantA, alphaA, WorkspaceRole.MEMBER, "Alpha A Member", alphaAEmail, true);
            seedUser(tenantB, ownerB, WorkspaceRole.OWNER, "Owner B", ownerBEmail, true);
            seedUser(tenantB, betaB, WorkspaceRole.MEMBER, "Beta B Member", betaBEmail, true);
        });

        String tokenB = Allure.step("2. Login sebagai owner Tenant B", () -> login(ownerBEmail));

        Allure.step("3. Tanpa filter, kembalikan hanya anggota Tenant B", () -> {
            JsonNode data = directoryData(tokenB, null);
            assertThat(data.path("totalElements").asLong()).isEqualTo(2);
            assertThat(emailsOf(data))
                .containsExactlyInAnyOrder(ownerBEmail, betaBEmail)
                .doesNotContain(ownerAEmail, alphaAEmail);
        });

        Allure.step("4. Filter email Tenant A, kembalikan hasil kosong", () -> {
            JsonNode data = directoryData(tokenB, alphaAEmail);
            assertThat(data.path("totalElements").asLong()).isZero();
            assertThat(emailsOf(data)).isEmpty();
        });
    }

    private void seedTenant(UUID tenantId) {
        jdbcTemplate.update(
            "INSERT INTO platform.tenants (id, slug, name) VALUES (?, ?, ?)",
            tenantId,
            "tenant-" + tenantId,
            "Directory E2E " + tenantId);
    }

    private void seedUser(
        UUID tenantId,
        UUID userId,
        String role,
        String fullName,
        String email,
        boolean active) {
        jdbcTemplate.update(
            "INSERT INTO platform.users (id, idp_subject, email, full_name, password, is_active) "
                + "VALUES (?, ?, ?, ?, ?, ?)",
            userId,
            "sub-" + userId,
            email,
            fullName,
            passwordEncoder.encode(RAW_PASSWORD),
            active);
        jdbcTemplate.update(
            "INSERT INTO platform.tenant_members (tenant_id, user_id, role) VALUES (?, ?, ?)",
            tenantId,
            userId,
            role);
    }

    private JsonNode directoryData(String token, String query) throws Exception {
        var request = get("/api/v1/directory/members")
            .header("Authorization", "Bearer " + token);
        if (query != null) {
            request = request.param("q", query);
        }
        String responseBody = mockMvc.perform(request)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200))
            .andReturn()
            .getResponse()
            .getContentAsString();
        Allure.addAttachment("GET /api/v1/directory/members Response", "application/json", responseBody);
        return objectMapper.readTree(responseBody).path("data");
    }

    private List<String> emailsOf(JsonNode data) {
        List<String> emails = new ArrayList<>();
        data.path("items").forEach(item -> emails.add(item.path("email").asText()));
        return emails;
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
