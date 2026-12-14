package com.hyperdata.proms.module.collaboration.notification.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.exception.CommonErrorCode;
import com.hyperdata.proms.common.exception.GlobalExceptionHandler;
import com.hyperdata.proms.common.exception.StaleVersionException;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationSettingsResponse;
import com.hyperdata.proms.module.collaboration.notification.dto.QuietHoursDto;
import com.hyperdata.proms.module.collaboration.notification.service.NotificationSettingsService;
import java.time.Instant;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
@DisplayName("NotificationSettingsController Standalone Tests")
class NotificationSettingsControllerTest {

    @Mock
    private NotificationSettingsService notificationSettingsService;

    @InjectMocks
    private NotificationSettingsController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        CurrentUser principal = new CurrentUser(UUID.randomUUID(), "user@acme.id", UUID.randomUUID(), "member", 1L);
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .setMessageConverters(new MappingJackson2HttpMessageConverter(new ObjectMapper().findAndRegisterModules()))
            .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GIVEN settings WHEN GET /api/v1/me/notification-settings THEN returns 200")
    void givenSettings_whenGetSettings_thenReturns200() throws Exception {
        NotificationSettingsResponse resp = new NotificationSettingsResponse(
            true, true, Map.of("mention", true), new QuietHoursDto(false, "22:00", "07:00"), false, Instant.now());
        given(notificationSettingsService.getSettings(any())).willReturn(resp);

        mockMvc.perform(get("/api/v1/me/notification-settings"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.sound").value(true));
    }

    @Test
    @DisplayName("GIVEN stale version WHEN PATCH /api/v1/me/notification-settings THEN returns 409")
    void givenStaleVersion_whenPatchSettings_thenReturns409() throws Exception {
        given(notificationSettingsService.updateSettings(any(), any()))
            .willThrow(new StaleVersionException("Stale", null));

        mockMvc.perform(patch("/api/v1/me/notification-settings")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"sound\":false}"))
            .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("GIVEN rate limit WHEN POST /api/v1/me/notification-settings/test THEN returns 200 or 429")
    void givenRateLimit_whenPostTest_thenReturns200Or429() throws Exception {
        mockMvc.perform(post("/api/v1/me/notification-settings/test"))
            .andExpect(status().isOk());

        doThrow(
            new BusinessException(CommonErrorCode.RATE_LIMIT_EXCEEDED, "Rate limited", HttpStatus.TOO_MANY_REQUESTS))
            .when(notificationSettingsService)
            .sendTestNotification(any());

        mockMvc.perform(post("/api/v1/me/notification-settings/test"))
            .andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.error.code").value(CommonErrorCode.RATE_LIMIT_EXCEEDED));
    }
}
