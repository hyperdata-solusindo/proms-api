package com.hyperdata.proms.integrations.identity.user;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

@Epic("Identity & Access Management")
@Feature("User Profile")
class UserProfileIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @DisplayName("GIVEN user terautentikasi WHEN memanggil GET /api/v1/me dan /api/v1/me/profile THEN mengembalikan data profil dan tenant")
    void shouldGetMeAndProfileSuccessfully() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String email = "profile-e2e-" + userId + "@hyperdata.co.id";
        String rawPassword = "SecretPassword123!";

        Allure.step("1. Seed tenant, user, dan membership di PostgreSQL", () -> {
            jdbcTemplate.update(
                "INSERT INTO platform.tenants (id, slug, name) VALUES (?, ?, ?)",
                tenantId, "tenant-" + tenantId, "Hyperdata Profile");
            jdbcTemplate.update(
                "INSERT INTO platform.users (id, idp_subject, email, full_name, password) VALUES (?, ?, ?, ?, ?)",
                userId, "sub-" + userId, email, "Profile E2E User", passwordEncoder.encode(rawPassword));
            jdbcTemplate.update(
                "INSERT INTO platform.tenant_members (tenant_id, user_id, role) VALUES (?, ?, ?)",
                tenantId, userId, "admin");
        });

        String token = Allure.step("2. Login untuk mendapatkan Bearer token", () -> {
            Allure.parameter("Email", email);
            String responseBody = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest(email, rawPassword))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

            Allure.addAttachment("Login Response", "application/json", responseBody);
            JsonNode root = objectMapper.readTree(responseBody);
            return root.path("data").path("token").asText();
        });

        Allure.step("3. Ambil ringkasan profil & tenant (GET /api/v1/me)", () -> {
            String meResponse = mockMvc.perform(get("/api/v1/me")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.data.user.fullName").value("Profile E2E User"))
                .andExpect(jsonPath("$.data.user.email").value(email))
                .andExpect(jsonPath("$.data.tenant.slug").value("tenant-" + tenantId))
                .andExpect(jsonPath("$.data.workspaceRole").value("admin"))
                .andReturn()
                .getResponse()
                .getContentAsString();
            Allure.addAttachment("GET /api/v1/me Response", "application/json", meResponse);
        });

        Allure.step("4. Ambil detail profil (GET /api/v1/me/profile)", () -> {
            String profileResponse = mockMvc.perform(get("/api/v1/me/profile")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andReturn()
                .getResponse()
                .getContentAsString();
            Allure.addAttachment("GET /api/v1/me/profile Response", "application/json", profileResponse);
        });
    }

    @Test
    @DisplayName("GIVEN request tanpa token WHEN memanggil GET /api/v1/me THEN mengembalikan HTTP 401")
    void shouldReturn401WhenUnauthenticated() throws Exception {
        mockMvc.perform(get("/api/v1/me"))
            .andExpect(status().isUnauthorized());
    }
}
