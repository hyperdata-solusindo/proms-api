package com.hyperdata.proms.module.work.standup.controller;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyperdata.proms.common.exception.GlobalExceptionHandler;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.work.standup.dto.StandupTodayResponse;
import com.hyperdata.proms.module.work.standup.service.StandupService;
import java.time.LocalDate;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
@DisplayName("StandupController Unit Tests")
class StandupControllerTest {

    @Mock
    private StandupService standupService;

    @InjectMocks
    private StandupController controller;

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
    @DisplayName("GIVEN authenticated user WHEN GET /api/v1/me/standup/today THEN returns 200")
    void getTodayMobile_returns200() throws Exception {
        StandupTodayResponse response = new StandupTodayResponse(
            LocalDate.of(2026, 10, 28), true, null, null, "09:00", false);
        when(standupService.getToday(eq(currentUser))).thenReturn(response);

        mockMvc.perform(get("/api/v1/me/standup/today"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.reportDate").value("2026-10-28"))
            .andExpect(jsonPath("$.data.required").value(true));

        verify(standupService).getToday(eq(currentUser));
    }

    @Test
    @DisplayName("GIVEN legacy path WHEN GET /api/v1/standups/me/today THEN still returns 200")
    void getTodayLegacy_stillReturns200() throws Exception {
        StandupTodayResponse response = new StandupTodayResponse(
            LocalDate.of(2026, 10, 28), false, "WEEKEND", null, null, false);
        when(standupService.getToday(eq(currentUser))).thenReturn(response);

        mockMvc.perform(get("/api/v1/standups/me/today"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.reason").value("WEEKEND"));
    }
}
