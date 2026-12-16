package com.hyperdata.proms.module.collaboration.realtime.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyperdata.proms.common.exception.GlobalExceptionHandler;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.collaboration.realtime.dto.BroadcastingAuthRequest;
import com.hyperdata.proms.module.collaboration.realtime.service.BroadcastingAuthService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
@DisplayName("BroadcastingController Unit Tests")
class BroadcastingControllerTest {

    @Mock
    private BroadcastingAuthService broadcastingAuthService;

    @InjectMocks
    private BroadcastingController controller;

    private MockMvc mockMvc;
    private CurrentUser currentUser;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
        currentUser = new CurrentUser(
            UUID.randomUUID(), "alex@example.com", UUID.randomUUID(), "member", 1L);
        SecurityContextHolder.getContext()
            .setAuthentication(new UsernamePasswordAuthenticationToken(currentUser, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GIVEN form payload WHEN POST /api/v1/broadcasting/auth THEN returns raw auth map")
    void authorize_returnsRawAuthMap() throws Exception {
        String socketId = "123456.7890123";
        String channelName = "private-tenant." + currentUser.activeTenantId()
            + ".user." + currentUser.userId();
        when(broadcastingAuthService.authorize(eq(currentUser), any(BroadcastingAuthRequest.class)))
            .thenReturn(Map.of("auth", "proms-test-key:deadbeef"));

        String body = mockMvc.perform(post("/api/v1/broadcasting/auth")
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .param("socket_id", socketId)
            .param("channel_name", channelName))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.auth").value("proms-test-key:deadbeef"))
            .andExpect(jsonPath("$.statusCode").doesNotExist())
            .andReturn()
            .getResponse()
            .getContentAsString();

        assertThat(body).doesNotContain("statusCode");

        ArgumentCaptor<BroadcastingAuthRequest> captor = ArgumentCaptor.forClass(BroadcastingAuthRequest.class);
        verify(broadcastingAuthService).authorize(eq(currentUser), captor.capture());
        assertThat(captor.getValue().socketId()).isEqualTo(socketId);
        assertThat(captor.getValue().channelName()).isEqualTo(channelName);
    }
}
