package com.hyperdata.proms.module.chat.message.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.chat.message.dto.ChatMessagePageResponse;
import com.hyperdata.proms.module.chat.message.dto.ChatMessageResponse;
import com.hyperdata.proms.module.chat.message.service.ChatMessageService;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class ChatMessageControllerTest {

    private MockMvc mockMvc;

    @Mock
    private ChatMessageService messageService;
    @InjectMocks
    private ChatMessageController controller;

    private final UUID tenantId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID channelId = UUID.randomUUID();
    private final UUID messageId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
        CurrentUser principal = new CurrentUser(userId, "budi@example.com", tenantId, "USER", 1L);
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GET /api/v1/chat/channels/{channelId}/messages returns 200 OK")
    void listMessages_returns200() throws Exception {
        when(messageService.listMessages(any(), any(), any(), any(), any(), any()))
            .thenReturn(new ChatMessagePageResponse(List.of(), null, false));

        mockMvc
            .perform(get("/api/v1/chat/channels/{channelId}/messages", channelId))
            .andExpect(status().isOk());
    }

    @Test
    @DisplayName("POST /api/v1/chat/channels/{channelId}/messages returns 201 Created")
    void sendMessage_returns201() throws Exception {
        when(messageService.sendMessage(any(), any(), any(), any()))
            .thenReturn(
                new ChatMessageResponse(
                    messageId, channelId, userId, null, null, "Halo", "[]", false, null, null, null,
                    null, OffsetDateTime.now(), OffsetDateTime.now()));

        mockMvc
            .perform(
                post("/api/v1/chat/channels/{channelId}/messages", channelId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"text\":\"Halo\"}"))
            .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("PATCH /api/v1/chat/messages/{messageId} returns 200 OK")
    void editMessage_returns200() throws Exception {
        when(messageService.editMessage(any(), any(), any(), any()))
            .thenReturn(
                new ChatMessageResponse(
                    messageId, channelId, userId, null, null, "Edited", "[]", false, null, null, null,
                    OffsetDateTime.now(), OffsetDateTime.now(), OffsetDateTime.now()));

        mockMvc
            .perform(
                patch("/api/v1/chat/messages/{messageId}", messageId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"text\":\"Edited\"}"))
            .andExpect(status().isOk());
    }

    @Test
    @DisplayName("DELETE /api/v1/chat/messages/{messageId} returns 200 OK")
    void deleteMessage_returns200() throws Exception {
        mockMvc
            .perform(delete("/api/v1/chat/messages/{messageId}", messageId))
            .andExpect(status().isOk());
    }

    @Test
    @DisplayName("POST /api/v1/chat/messages/{messageId}/pin returns 200 OK")
    void togglePinMessage_returns200() throws Exception {
        when(messageService.togglePinMessage(any(), any(), any()))
            .thenReturn(
                new ChatMessageResponse(
                    messageId, channelId, userId, null, null, "Halo", "[]", true,
                    OffsetDateTime.now(), userId, null, null, OffsetDateTime.now(),
                    OffsetDateTime.now()));

        mockMvc
            .perform(post("/api/v1/chat/messages/{messageId}/pin", messageId))
            .andExpect(status().isOk());
    }
}
