package com.hyperdata.proms.integrations.identity.auth;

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
@Feature("Authentication")
class AuthIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @DisplayName("GIVEN user terdaftar WHEN login dengan kredensial valid, akses /me, lalu logout THEN seluruh alur berhasil dan token tidak berlaku setelah logout")
    void shouldLoginAccessMeAndLogoutEndToEnd() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String email = "auth-e2e-" + userId + "@hyperdata.co.id";
        String rawPassword = "SecretPassword123!";

        Allure.step("1. Seed tenant, user, dan membership di PostgreSQL", () -> {
            jdbcTemplate.update(
                "INSERT INTO platform.tenants (id, slug, name) VALUES (?, ?, ?)",
                tenantId, "tenant-" + tenantId, "Hyperdata Test");
            jdbcTemplate.update(
                "INSERT INTO platform.users (id, idp_subject, email, full_name, password) VALUES (?, ?, ?, ?, ?)",
                userId, "sub-" + userId, email, "Auth E2E User", passwordEncoder.encode(rawPassword));
            jdbcTemplate.update(
                "INSERT INTO platform.tenant_members (tenant_id, user_id, role) VALUES (?, ?, ?)",
                tenantId, userId, "member");
        });

        String token = Allure.step("2. Login dengan kredensial valid (POST /api/v1/auth/login)", () -> {
            Allure.parameter("Email", email);
            String responseBody = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest(email, rawPassword))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.user.email").value(email))
                .andReturn()
                .getResponse()
                .getContentAsString();

            Allure.addAttachment("Login Response", "application/json", responseBody);
            JsonNode root = objectMapper.readTree(responseBody);
            return root.path("data").path("token").asText();
        });

        Allure.step("3. Akses GET /api/v1/me dengan Bearer token", () -> {
            String meResponse = mockMvc.perform(get("/api/v1/me")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.data.user.email").value(email))
                .andReturn()
                .getResponse()
                .getContentAsString();
            Allure.addAttachment("GET /api/v1/me Response", "application/json", meResponse);
        });

        Allure.step("4. Logout (POST /api/v1/auth/logout)", () -> {
            String logoutResponse = mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andReturn()
                .getResponse()
                .getContentAsString();
            Allure.addAttachment("Logout Response", "application/json", logoutResponse);
        });

        Allure.step("5. Verifikasi token sudah tidak berlaku setelah logout", () -> {
            mockMvc.perform(get("/api/v1/me")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
        });
    }

    @Test
    @DisplayName("GIVEN kredensial tidak valid WHEN POST /api/v1/auth/login THEN mengembalikan HTTP 401")
    void shouldReturn401WhenCredentialsInvalid() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(
                new LoginRequest("nonexistent@hyperdata.co.id", "WrongPassword123!"))))
            .andExpect(status().isUnauthorized());
    }
}
