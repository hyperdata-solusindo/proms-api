package com.hyperdata.proms.module.work.focus.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.hyperdata.proms.common.exception.GlobalExceptionHandler;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.work.focus.dto.CreateFocusSessionRequest;
import com.hyperdata.proms.module.work.focus.dto.FocusMetaResponse;
import com.hyperdata.proms.module.work.focus.dto.FocusQueryRequest;
import com.hyperdata.proms.module.work.focus.dto.FocusSessionListResult;
import com.hyperdata.proms.module.work.focus.dto.FocusSessionResponse;
import com.hyperdata.proms.module.work.focus.dto.FocusSummaryResponse;
import com.hyperdata.proms.module.work.focus.service.FocusService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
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
@DisplayName("FocusController Unit Tests")
class FocusControllerTest {

    @Mock
    private FocusService focusService;

    @InjectMocks
    private FocusController controller;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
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
    @DisplayName("GIVEN date range WHEN GET /api/v1/focus-sessions THEN returns 200 with meta")
    void listSessions_returns200WithMeta() throws Exception {
        UUID sessionId = UUID.randomUUID();
        FocusSummaryResponse summary = new FocusSummaryResponse(
            12600, 210, 2400, LocalDate.of(2026, 10, 26), LocalDate.of(2026, 11, 1));
        FocusSessionListResult result = new FocusSessionListResult(
            List.of(new FocusSessionResponse(
                sessionId,
                Instant.parse("2026-10-28T01:00:00Z"),
                Instant.parse("2026-10-28T01:50:00Z"),
                3000,
                50,
                LocalDate.of(2026, 10, 28))),
            new FocusMetaResponse(summary));
        when(focusService.listSessions(eq(currentUser), any(FocusQueryRequest.class))).thenReturn(result);

        mockMvc.perform(get("/api/v1/focus-sessions")
            .param("from", "2026-10-26")
            .param("to", "2026-11-01"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].durationMin").value(50))
            .andExpect(jsonPath("$.meta.summary.capacityMin").value(2400));

        verify(focusService).listSessions(
            eq(currentUser),
            eq(new FocusQueryRequest(LocalDate.of(2026, 10, 26), LocalDate.of(2026, 11, 1))));
    }

    @Test
    @DisplayName("GIVEN valid payload WHEN POST /api/v1/focus-sessions THEN returns 201")
    void save_returns201() throws Exception {
        UUID taskId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        Instant startedAt = Instant.parse("2026-10-28T01:00:00Z");
        Instant endedAt = Instant.parse("2026-10-28T01:50:00Z");
        CreateFocusSessionRequest request = new CreateFocusSessionRequest(startedAt, endedAt, taskId);
        when(focusService.save(eq(currentUser), any(CreateFocusSessionRequest.class), any()))
            .thenReturn(new FocusSessionResponse(
                sessionId, startedAt, endedAt, 3000, 50, LocalDate.of(2026, 10, 28)));

        mockMvc.perform(post("/api/v1/focus-sessions")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of(
                "startedAt", startedAt.toString(),
                "endedAt", endedAt.toString(),
                "taskId", taskId.toString()))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.durationSec").value(3000));

        verify(focusService).save(eq(currentUser), eq(request), isNull());
    }

    @Test
    @DisplayName("GIVEN Idempotency-Key WHEN POST /api/v1/focus-sessions THEN forwards key")
    void save_withIdempotencyKey_forwardsKey() throws Exception {
        UUID sessionId = UUID.randomUUID();
        Instant startedAt = Instant.parse("2026-10-28T01:00:00Z");
        Instant endedAt = Instant.parse("2026-10-28T01:50:00Z");
        CreateFocusSessionRequest request = new CreateFocusSessionRequest(startedAt, endedAt, null);
        when(focusService.save(eq(currentUser), any(CreateFocusSessionRequest.class), eq("idem-123")))
            .thenReturn(new FocusSessionResponse(
                sessionId, startedAt, endedAt, 3000, 50, LocalDate.of(2026, 10, 28)));

        mockMvc.perform(post("/api/v1/focus-sessions")
            .header("Idempotency-Key", "idem-123")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of(
                "startedAt", startedAt.toString(),
                "endedAt", endedAt.toString()))))
            .andExpect(status().isCreated());

        verify(focusService).save(eq(currentUser), eq(request), eq("idem-123"));
    }
}
