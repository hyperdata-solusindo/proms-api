package com.hyperdata.proms.integrations.chat;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

@Epic("Chat & Messaging")
@Feature("Channel, Messaging & Interactions")
class ChatIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String seedUserAndLogin(UUID tenantId, UUID userId) throws Exception {
        String email = "chat-e2e-" + userId + "@hyperdata.co.id";
        String pass = "SecretPassword123!";

        jdbcTemplate.update(
            "INSERT INTO platform.tenants (id, slug, name) VALUES (?, ?, ?)",
            tenantId, "tenant-" + tenantId, "Tenant " + tenantId);
        jdbcTemplate.update(
            "INSERT INTO platform.users (id, idp_subject, email, full_name, password) VALUES (?, ?, ?, ?, ?)",
            userId, "sub-" + userId, email, "Chat User", passwordEncoder.encode(pass));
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

    @Test
    @DisplayName("GIVEN user terautentikasi WHEN membuat channel, mengirim pesan, memberi reaksi, pin, dan hapus pesan THEN seluruh alur berhasil")
    void shouldCompleteChannelAndMessagingFlow() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String token = Allure.step("1. Seed tenant, user, dan login", () -> seedUserAndLogin(tenantId, userId));

        String channelId = Allure.step("2. Buat channel baru (POST /api/v1/chat/channels)", () -> {
            String body = objectMapper.writeValueAsString(Map.of(
                "name", "general-e2e",
                "type", "public",
                "memberIds", List.of()));
            String res = mockMvc.perform(post("/api/v1/chat/channels")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("general-e2e"))
                .andReturn()
                .getResponse()
                .getContentAsString();
            Allure.addAttachment("Create Channel Response", "application/json", res);
            return objectMapper.readTree(res).path("data").path("id").asText();
        });

        String messageId = Allure.step("3. Kirim pesan ke channel (POST /api/v1/chat/channels/{id}/messages)", () -> {
            String msgBody = objectMapper.writeValueAsString(Map.of("text", "Halo tim E2E!"));
            String res = mockMvc.perform(post("/api/v1/chat/channels/{channelId}/messages", channelId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(msgBody))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
            Allure.addAttachment("Send Message Response", "application/json", res);
            return objectMapper.readTree(res).path("data").path("id").asText();
        });

        Allure.step("4. Cek reaksi & pin pesan", () -> {
            mockMvc.perform(get("/api/v1/chat/messages/{messageId}/reactions", messageId)
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

            mockMvc.perform(post("/api/v1/chat/messages/{messageId}/pin", messageId)
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        });

        Allure.step("5. Ambil daftar channel & hapus pesan", () -> {
            String listRes = mockMvc.perform(get("/api/v1/chat/channels")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
            Allure.addAttachment("List Channels Response", "application/json", listRes);

            mockMvc.perform(delete("/api/v1/chat/messages/{messageId}", messageId)
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        });
    }

    @Test
    @DisplayName("GIVEN channel milik tenant A WHEN diakses user tenant B THEN ditolak (404)")
    void shouldReturn404WhenCrossTenantChannelAccess() throws Exception {
        String tokenA = seedUserAndLogin(UUID.randomUUID(), UUID.randomUUID());
        String res = mockMvc.perform(post("/api/v1/chat/channels")
            .header("Authorization", "Bearer " + tokenA)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of(
                "name", "secret-channel",
                "type", "private",
                "memberIds", List.of()))))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
        String channelId = objectMapper.readTree(res).path("data").path("id").asText();

        String tokenB = seedUserAndLogin(UUID.randomUUID(), UUID.randomUUID());
        mockMvc.perform(get("/api/v1/chat/channels/{channelId}/messages", channelId)
            .header("Authorization", "Bearer " + tokenB))
            .andExpect(status().isNotFound());
    }
}
