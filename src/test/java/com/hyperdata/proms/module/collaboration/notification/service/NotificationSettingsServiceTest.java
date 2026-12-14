package com.hyperdata.proms.module.collaboration.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.exception.IfMatchRequiredException;
import com.hyperdata.proms.common.exception.StaleVersionException;
import com.hyperdata.proms.common.ratelimit.model.RateLimitResult;
import com.hyperdata.proms.common.ratelimit.service.RateLimitService;
import com.hyperdata.proms.common.security.CurrentUser;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationSettingsResponse;
import com.hyperdata.proms.module.collaboration.notification.dto.QuietHoursDto;
import com.hyperdata.proms.module.collaboration.notification.dto.UpdateNotificationSettingsRequest;
import com.hyperdata.proms.module.collaboration.notification.entity.NotificationOutboxEvent;
import com.hyperdata.proms.module.collaboration.notification.entity.UserPreference;
import com.hyperdata.proms.module.collaboration.notification.entity.UserPreferenceId;
import com.hyperdata.proms.module.collaboration.notification.repository.NotificationOutboxRepository;
import com.hyperdata.proms.module.collaboration.notification.repository.UserPreferenceRepository;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("NotificationSettingsService Unit Tests")
class NotificationSettingsServiceTest {

    @Mock
    private UserPreferenceRepository userPreferenceRepository;

    @Mock
    private NotificationOutboxRepository notificationOutboxRepository;

    @Mock
    private RateLimitService rateLimitService;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    private NotificationSettingsService service;
    private UUID tenantId;
    private UUID userId;
    private CurrentUser currentUser;

    @BeforeEach
    void setUp() {
        service = new NotificationSettingsService(
            userPreferenceRepository,
            notificationOutboxRepository,
            rateLimitService,
            objectMapper);
        tenantId = UUID.randomUUID();
        userId = UUID.randomUUID();
        currentUser = new CurrentUser(userId, "user@acme.id", tenantId, "member", 1L);
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @DisplayName("GIVEN no UserPreference row WHEN getSettings THEN returns defaults with null version")
    void givenNoRow_whenGetSettings_thenReturnsDefaults() {
        given(userPreferenceRepository.findById(new UserPreferenceId(tenantId, userId)))
            .willReturn(Optional.empty());

        NotificationSettingsResponse response = service.getSettings(currentUser);

        assertThat(response.sound()).isTrue();
        assertThat(response.desktop()).isTrue();
        assertThat(response.muteWeekends()).isFalse();
        assertThat(response.quietHours().from()).isEqualTo("22:00");
        assertThat(response.version()).isNull();
    }

    @Test
    @DisplayName("GIVEN existing UserPreference WHEN updateSettings with matching If-Match THEN merges and saves")
    void givenExistingRow_whenUpdateWithMatchingIfMatch_thenMergesAndSaves() {
        Instant version = Instant.parse("2026-12-15T01:00:00Z");
        UserPreference pref = new UserPreference();
        pref.setId(new UserPreferenceId(tenantId, userId));
        pref.setNotificationSettings("{\"sound\":true,\"desktop\":true}");
        pref.setUpdatedAt(version);

        MockHttpServletRequest httpRequest = new MockHttpServletRequest();
        httpRequest.addHeader("If-Match", "\"" + version.toEpochMilli() + "\"");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(httpRequest));
        given(userPreferenceRepository.findById(new UserPreferenceId(tenantId, userId)))
            .willReturn(Optional.of(pref));
        given(userPreferenceRepository.saveAndFlush(any(UserPreference.class))).willAnswer(inv -> inv.getArgument(0));

        NotificationSettingsResponse updated = service.updateSettings(
            currentUser,
            new UpdateNotificationSettingsRequest(
                false, null, Map.of("mention", false), new QuietHoursDto(true, "23:00", "06:00"), true));

        assertThat(updated.sound()).isFalse();
        assertThat(updated.types().get("mention")).isFalse();
        assertThat(updated.quietHours().enabled()).isTrue();
        assertThat(updated.quietHours().from()).isEqualTo("23:00");
        assertThat(updated.muteWeekends()).isTrue();
    }

    @Test
    @DisplayName("GIVEN existing UserPreference WHEN updateSettings with mismatched or missing If-Match THEN throws")
    void givenExistingRow_whenUpdateWithBadIfMatch_thenThrows() {
        Instant version = Instant.parse("2026-12-15T01:00:00Z");
        UserPreference pref = new UserPreference();
        pref.setId(new UserPreferenceId(tenantId, userId));
        pref.setUpdatedAt(version);

        given(userPreferenceRepository.findById(new UserPreferenceId(tenantId, userId)))
            .willReturn(Optional.of(pref));

        UpdateNotificationSettingsRequest req = new UpdateNotificationSettingsRequest(false, null, null, null, null);
        assertThatThrownBy(() -> service.updateSettings(currentUser, req))
            .isInstanceOf(IfMatchRequiredException.class);

        MockHttpServletRequest staleRequest = new MockHttpServletRequest();
        staleRequest.addHeader("If-Match", "\"" + version.minusSeconds(60).toEpochMilli() + "\"");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(staleRequest));
        assertThatThrownBy(() -> service.updateSettings(currentUser, req))
            .isInstanceOf(StaleVersionException.class);
    }

    @Test
    @DisplayName("GIVEN RateLimitService allows WHEN sendTestNotification THEN saves outbox event")
    void givenRateLimitAllows_whenSendTestNotification_thenSavesOutboxEvent() {
        given(rateLimitService.tryAcquire(any())).willReturn(new RateLimitResult(true, 0L, 1L, 0, null));

        service.sendTestNotification(currentUser);

        verify(notificationOutboxRepository).save(any(NotificationOutboxEvent.class));
    }

    @Test
    @DisplayName("GIVEN RateLimitService rejects WHEN sendTestNotification THEN throws TOO_MANY_REQUESTS")
    void givenRateLimitRejects_whenSendTestNotification_thenThrowsTooManyRequests() {
        given(rateLimitService.tryAcquire(any())).willReturn(new RateLimitResult(false, 0L, 1L, 60, "test"));

        assertThatThrownBy(() -> service.sendTestNotification(currentUser))
            .isInstanceOf(BusinessException.class);
        verify(notificationOutboxRepository, never()).save(any());
    }
}
