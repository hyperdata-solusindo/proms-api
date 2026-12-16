package com.hyperdata.proms.module.chat.channel.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.common.exception.GlobalExceptionHandler;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.chat.channel.constant.ChatChannelMemberRole;
import com.hyperdata.proms.module.chat.channel.constant.ChatChannelScope;
import com.hyperdata.proms.module.chat.channel.constant.ChatChannelType;
import com.hyperdata.proms.module.chat.channel.dto.AddChannelMemberRequest;
import com.hyperdata.proms.module.chat.channel.dto.ChannelMemberResponse;
import com.hyperdata.proms.module.chat.channel.dto.ChannelResponse;
import com.hyperdata.proms.module.chat.channel.dto.CreateChannelRequest;
import com.hyperdata.proms.module.chat.channel.dto.CreateDirectChatRequest;
import com.hyperdata.proms.module.chat.channel.service.ChatChannelService;
import java.time.Instant;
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
@DisplayName("ChatChannelController Unit Tests")
class ChatChannelControllerTest {

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private ChatChannelService chatChannelService;

    @InjectMocks
    private ChatChannelController controller;

    private final UUID tenantId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
        CurrentUser currentUser = new CurrentUser(userId, "alex@example.com", tenantId, "member", 1L);
        SecurityContextHolder.getContext()
            .setAuthentication(new UsernamePasswordAuthenticationToken(currentUser, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GET /api/v1/chat/channels returns 200 with channels")
    void listChannels_returns200() throws Exception {
        ChannelResponse channel = new ChannelResponse(
            UUID.randomUUID(),
            "general",
            "general",
            "General chat",
            "",
            ChatChannelScope.WORKSPACE,
            ChatChannelType.PUBLIC,
            null,
            null,
            true,
            false,
            userId,
            Instant.now(),
            Instant.now());

        when(chatChannelService.listChannels(tenantId, userId)).thenReturn(List.of(channel));

        mockMvc.perform(get("/api/v1/chat/channels"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200))
            .andExpect(jsonPath("$.data[0].name").value("general"));
    }

    @Test
    @DisplayName("POST /api/v1/chat/channels returns 201 with created channel")
    void createChannel_returns201() throws Exception {
        CreateChannelRequest request = new CreateChannelRequest(
            "engineering", "Eng", "Topic", ChatChannelScope.WORKSPACE, ChatChannelType.PUBLIC, null, null);
        ChannelResponse created = new ChannelResponse(
            UUID.randomUUID(),
            "engineering",
            "engineering",
            "Eng",
            "Topic",
            ChatChannelScope.WORKSPACE,
            ChatChannelType.PUBLIC,
            null,
            null,
            false,
            false,
            userId,
            Instant.now(),
            Instant.now());

        when(chatChannelService.createChannel(eq(tenantId), eq(userId), any(CreateChannelRequest.class)))
            .thenReturn(created);

        mockMvc.perform(post("/api/v1/chat/channels")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.statusCode").value(200))
            .andExpect(jsonPath("$.data.slug").value("engineering"));
    }

    @Test
    @DisplayName("POST /api/v1/chat/direct returns 200 with direct channel")
    void getOrCreateDirectChat_returns200() throws Exception {
        UUID targetUserId = UUID.randomUUID();
        CreateDirectChatRequest request = new CreateDirectChatRequest(targetUserId);
        ChannelResponse dm = new ChannelResponse(
            UUID.randomUUID(),
            "dm-" + userId + "-" + targetUserId,
            null,
            "",
            "",
            ChatChannelScope.WORKSPACE,
            ChatChannelType.DIRECT_MESSAGE,
            null,
            null,
            false,
            false,
            userId,
            Instant.now(),
            Instant.now());

        when(chatChannelService.getOrCreateDirectChat(
            eq(tenantId), eq(userId), any(CreateDirectChatRequest.class)))
            .thenReturn(dm);

        mockMvc.perform(post("/api/v1/chat/direct")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200))
            .andExpect(jsonPath("$.data.type").value(ChatChannelType.DIRECT_MESSAGE));
    }

    @Test
    @DisplayName("GET /api/v1/chat/channels/{channelId}/members returns 200 with members")
    void listChannelMembers_returns200() throws Exception {
        UUID channelId = UUID.randomUUID();
        ChannelMemberResponse member = new ChannelMemberResponse(
            UUID.randomUUID(),
            channelId,
            userId,
            "Alex Rivera",
            "alex@example.com",
            "https://cdn.example.com/a.png",
            ChatChannelMemberRole.CREATOR,
            false,
            false,
            Instant.now());

        when(chatChannelService.listChannelMembers(tenantId, channelId)).thenReturn(List.of(member));

        mockMvc.perform(get("/api/v1/chat/channels/{channelId}/members", channelId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200))
            .andExpect(jsonPath("$.data[0].name").value("Alex Rivera"));
    }

    @Test
    @DisplayName("POST /api/v1/chat/channels/{channelId}/read returns 200")
    void markAsRead_returns200() throws Exception {
        UUID channelId = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/chat/channels/{channelId}/read", channelId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200));
    }

    @Test
    @DisplayName("POST /api/v1/chat/channels/{channelId}/hide returns 200")
    void hideChannel_returns200() throws Exception {
        UUID channelId = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/chat/channels/{channelId}/hide", channelId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200));
    }

    @Test
    @DisplayName("POST /api/v1/chat/channels/{channelId}/clear returns 200")
    void clearChannel_returns200() throws Exception {
        UUID channelId = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/chat/channels/{channelId}/clear", channelId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200));
    }

    @Test
    @DisplayName("POST /api/v1/chat/channels/{channelId}/members returns 200")
    void addChannelMember_returns200() throws Exception {
        UUID channelId = UUID.randomUUID();
        UUID targetUserId = UUID.randomUUID();
        AddChannelMemberRequest request = new AddChannelMemberRequest(targetUserId);

        mockMvc.perform(post("/api/v1/chat/channels/{channelId}/members", channelId)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200));

        verify(chatChannelService).addChannelMember(
            eq(tenantId), eq(userId), eq(channelId), eq(request));
    }
}
