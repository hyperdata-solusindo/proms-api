package com.hyperdata.proms.module.work.focus.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.hyperdata.proms.common.exception.ValidationException;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.work.focus.dto.CreateFocusSessionRequest;
import com.hyperdata.proms.module.work.focus.dto.FocusQueryRequest;
import com.hyperdata.proms.module.work.focus.dto.FocusSessionListResult;
import com.hyperdata.proms.module.work.focus.dto.FocusSessionResponse;
import com.hyperdata.proms.module.work.focus.entity.FocusSession;
import com.hyperdata.proms.module.work.focus.repository.FocusDurationSum;
import com.hyperdata.proms.module.work.focus.repository.FocusSessionRepository;
import com.hyperdata.proms.module.work.points.client.contract.PointClient;
import com.hyperdata.proms.module.work.points.dto.FocusPointAward;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
@DisplayName("FocusService Unit Tests")
class FocusServiceTest {

    @Mock
    private FocusSessionRepository focusSessionRepository;

    @Mock
    private PointClient pointClient;

    @Mock
    private ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private FocusService service;
    private UUID tenantId;
    private UUID userId;
    private CurrentUser currentUser;

    @BeforeEach
    void setUp() {
        ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        service = new FocusService(focusSessionRepository, pointClient, redisTemplateProvider, objectMapper);
        tenantId = UUID.randomUUID();
        userId = UUID.randomUUID();
        currentUser = new CurrentUser(userId, "alex@example.com", tenantId, "member", 1L);
    }

    @Test
    @DisplayName("Given sessions in range, When listSessions, Then returns sessions and weekly summary")
    void listSessions_returnsSessionsAndSummary() {
        Instant startedAt = Instant.parse("2026-10-28T01:00:00Z");
        Instant endedAt = Instant.parse("2026-10-28T01:50:00Z");
        FocusSession session = session(startedAt, endedAt, 3000);
        FocusQueryRequest request = new FocusQueryRequest(
            LocalDate.of(2026, 10, 26), LocalDate.of(2026, 11, 1));

        when(focusSessionRepository.findUserSessionsInRange(
            eq(tenantId), eq(userId), any(Instant.class), any(Instant.class)))
            .thenReturn(List.of(session));
        when(focusSessionRepository.sumUserDurationInRange(
            eq(tenantId), eq(userId), any(Instant.class), any(Instant.class)))
            .thenReturn(new FocusDurationSum(12600));

        FocusSessionListResult result = service.listSessions(currentUser, request);

        assertThat(result.sessions()).hasSize(1);
        assertThat(result.sessions().getFirst().durationMin()).isEqualTo(50);
        assertThat(result.sessions().getFirst().date()).isEqualTo(LocalDate.of(2026, 10, 28));
        assertThat(result.meta().summary().totalSec()).isEqualTo(12600);
        assertThat(result.meta().summary().totalMin()).isEqualTo(210);
        assertThat(result.meta().summary().capacityMin()).isEqualTo(2400);
        assertThat(result.meta().summary().weekStart()).isEqualTo(request.from());
        assertThat(result.meta().summary().weekEnd()).isEqualTo(request.to());
    }

    @Test
    @DisplayName("Given valid session, When save, Then saves session and awards one focus point")
    void save_validSession_savesAndAwardsPoint() {
        Instant startedAt = Instant.parse("2026-10-28T01:00:00Z");
        Instant endedAt = Instant.parse("2026-10-28T01:50:00Z");
        CreateFocusSessionRequest request = new CreateFocusSessionRequest(
            startedAt, endedAt, UUID.randomUUID());
        UUID sessionId = UUID.randomUUID();

        when(focusSessionRepository.save(any(FocusSession.class))).thenAnswer(invocation -> {
            FocusSession saved = invocation.getArgument(0);
            saved.setId(sessionId);
            return saved;
        });

        FocusSessionResponse response = service.save(currentUser, request, null);

        assertThat(response.id()).isEqualTo(sessionId);
        assertThat(response.durationSec()).isEqualTo(3000);
        assertThat(response.durationMin()).isEqualTo(50);

        ArgumentCaptor<FocusPointAward> captor = ArgumentCaptor.forClass(FocusPointAward.class);
        verify(pointClient).awardFocusSession(captor.capture());
        assertThat(captor.getValue().sessionId()).isEqualTo(sessionId);
        assertThat(captor.getValue().tenantId()).isEqualTo(tenantId);
        assertThat(captor.getValue().userId()).isEqualTo(userId);
    }

    @Test
    @DisplayName("Given duration below minimum, When save, Then throws BR-FC-01 validation on endedAt")
    void save_shortDuration_throwsValidationException() {
        Instant startedAt = Instant.parse("2026-10-28T01:00:00Z");
        CreateFocusSessionRequest request = new CreateFocusSessionRequest(
            startedAt, startedAt.plusSeconds(30), UUID.randomUUID());

        assertThatThrownBy(() -> service.save(currentUser, request, null))
            .isInstanceOf(ValidationException.class)
            .satisfies(ex -> {
                ValidationException validation = (ValidationException) ex;
                assertThat(validation.getCode()).isEqualTo("BR-FC-01");
                assertThat(validation.getFieldErrors()).hasSize(1);
                assertThat(validation.getFieldErrors().getFirst().field()).isEqualTo("endedAt");
            });
        verify(focusSessionRepository, never()).save(any());
        verify(pointClient, never()).awardFocusSession(any());
    }

    @Test
    @DisplayName("Given cached idempotency key, When save, Then returns cached response without insert")
    void save_cachedIdempotencyKey_returnsCachedResponse() throws Exception {
        Instant startedAt = Instant.parse("2026-10-28T01:00:00Z");
        Instant endedAt = Instant.parse("2026-10-28T01:50:00Z");
        CreateFocusSessionRequest request = new CreateFocusSessionRequest(startedAt, endedAt, null);
        UUID sessionId = UUID.randomUUID();
        FocusSessionResponse cached = new FocusSessionResponse(
            sessionId, startedAt, endedAt, 3000, 50, LocalDate.of(2026, 10, 28));
        ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

        when(redisTemplateProvider.getIfAvailable()).thenReturn(redisTemplate);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenReturn(objectMapper.writeValueAsString(cached));

        FocusSessionResponse response = service.save(currentUser, request, "idem-123");

        assertThat(response).isEqualTo(cached);
        verify(focusSessionRepository, never()).save(any());
        verify(pointClient, never()).awardFocusSession(any());
    }

    private FocusSession session(Instant startedAt, Instant endedAt, int durationSec) {
        FocusSession session = new FocusSession();
        session.setId(UUID.randomUUID());
        session.setTenantId(tenantId);
        session.setUserId(userId);
        session.setStartedAt(startedAt);
        session.setEndedAt(endedAt);
        session.setDurationSec(durationSec);
        return session;
    }
}
