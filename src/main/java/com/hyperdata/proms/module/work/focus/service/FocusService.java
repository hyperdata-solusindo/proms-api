package com.hyperdata.proms.module.work.focus.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.common.exception.ValidationException;
import com.hyperdata.proms.common.response.FieldErrorDetail;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.TenantScoped;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.common.validation.YaviValidator;
import com.hyperdata.proms.module.work.focus.constant.FocusCapacity;
import com.hyperdata.proms.module.work.focus.constant.FocusDuration;
import com.hyperdata.proms.module.work.focus.constant.FocusErrorCode;
import com.hyperdata.proms.module.work.focus.constant.FocusLimits;
import com.hyperdata.proms.module.work.focus.dto.CreateFocusSessionRequest;
import com.hyperdata.proms.module.work.focus.dto.FocusMetaResponse;
import com.hyperdata.proms.module.work.focus.dto.FocusQueryRequest;
import com.hyperdata.proms.module.work.focus.dto.FocusSessionListResult;
import com.hyperdata.proms.module.work.focus.dto.FocusSessionResponse;
import com.hyperdata.proms.module.work.focus.dto.FocusSummaryResponse;
import com.hyperdata.proms.module.work.focus.entity.FocusSession;
import com.hyperdata.proms.module.work.focus.repository.FocusSessionRepository;
import com.hyperdata.proms.module.work.points.client.contract.PointClient;
import com.hyperdata.proms.module.work.points.dto.FocusPointAward;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@TenantScoped
public class FocusService {

    private final FocusSessionRepository focusSessionRepository;
    private final PointClient pointClient;
    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public FocusSessionListResult listSessions(CurrentUser currentUser, FocusQueryRequest request) {
        YaviValidator.validateAndThrow(FocusQueryRequest.VALIDATOR, request);

        Instant from = request.from().atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant to = request.to().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

        List<FocusSessionResponse> sessions = focusSessionRepository
            .findUserSessionsInRange(currentUser.activeTenantId(), currentUser.userId(), from, to)
            .stream()
            .map(this::toResponse)
            .toList();

        long totalSec = focusSessionRepository
            .sumUserDurationInRange(currentUser.activeTenantId(), currentUser.userId(), from, to)
            .totalSec();
        FocusSummaryResponse summary = new FocusSummaryResponse(
            totalSec,
            totalSec / FocusDuration.SECONDS_PER_MINUTE,
            FocusCapacity.WEEKLY_MIN,
            request.from(),
            request.to());

        return new FocusSessionListResult(sessions, new FocusMetaResponse(summary));
    }

    @Transactional
    public FocusSessionResponse save(
        CurrentUser currentUser,
        CreateFocusSessionRequest request,
        String idempotencyKey) {
        YaviValidator.validateAndThrow(CreateFocusSessionRequest.VALIDATOR, request);
        validateDuration(request.startedAt(), request.endedAt());

        String normalizedKey = normalizeIdempotencyKey(idempotencyKey);
        if (normalizedKey != null) {
            FocusSessionResponse cached = readIdempotencyCache(
                currentUser.activeTenantId(), currentUser.userId(), normalizedKey);
            if (cached != null) {
                return cached;
            }
        }

        long durationSec = Duration.between(request.startedAt(), request.endedAt()).getSeconds();
        FocusSession entity = new FocusSession();
        entity.setTenantId(currentUser.activeTenantId());
        entity.setUserId(currentUser.userId());
        entity.setStartedAt(request.startedAt());
        entity.setEndedAt(request.endedAt());
        entity.setDurationSec((int) durationSec);

        FocusSession saved = focusSessionRepository.save(entity);
        FocusPointAward award = new FocusPointAward(
            saved.getId(),
            currentUser.activeTenantId(),
            currentUser.userId(),
            Instant.now());
        pointClient.awardFocusSession(award);

        FocusSessionResponse response = toResponse(saved);
        if (normalizedKey != null) {
            writeIdempotencyCache(
                currentUser.activeTenantId(), currentUser.userId(), normalizedKey, response);
        }
        return response;
    }

    private void validateDuration(Instant startedAt, Instant endedAt) {
        long seconds = Duration.between(startedAt, endedAt).getSeconds();
        if (!endedAt.isAfter(startedAt)
            || seconds < FocusDuration.MIN_SEC
            || seconds > FocusDuration.MAX_SEC) {
            String message = Messages.get("focus.error.duration");
            throw new ValidationException(
                FocusErrorCode.DURATION_INVALID,
                Messages.get("focus.error.duration.title"),
                null,
                List.of(new FieldErrorDetail("endedAt", message)));
        }
    }

    private FocusSessionResponse toResponse(FocusSession session) {
        return new FocusSessionResponse(
            session.getId(),
            session.getStartedAt(),
            session.getEndedAt(),
            session.getDurationSec(),
            session.getDurationSec() / FocusDuration.SECONDS_PER_MINUTE,
            session.getStartedAt().atZone(ZoneOffset.UTC).toLocalDate());
    }

    private String normalizeIdempotencyKey(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        String trimmed = key.trim();
        return trimmed.length() >= FocusLimits.IDEMPOTENCY_KEY_MIN
            && trimmed.length() <= FocusLimits.IDEMPOTENCY_KEY_MAX
                ? trimmed
                : null;
    }

    private FocusSessionResponse readIdempotencyCache(UUID tenantId, UUID userId, String key) {
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null) {
            return null;
        }
        try {
            String cached = redis.opsForValue().get(buildIdempotencyCacheKey(tenantId, userId, key));
            return cached == null || cached.isBlank()
                ? null
                : objectMapper.readValue(cached, FocusSessionResponse.class);
        } catch (Exception ex) {
            log.warn("Failed reading focus session idempotency cache", ex);
            return null;
        }
    }

    private void writeIdempotencyCache(UUID tenantId, UUID userId, String key, FocusSessionResponse response) {
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        try {
            redis.opsForValue()
                .set(
                    buildIdempotencyCacheKey(tenantId, userId, key),
                    objectMapper.writeValueAsString(response),
                    FocusLimits.IDEMPOTENCY_TTL);
        } catch (Exception ex) {
            log.warn("Failed writing focus session idempotency cache", ex);
        }
    }

    private String buildIdempotencyCacheKey(UUID tenantId, UUID userId, String key) {
        return FocusLimits.IDEMPOTENCY_PREFIX + tenantId + ":" + userId + ":" + key;
    }
}
