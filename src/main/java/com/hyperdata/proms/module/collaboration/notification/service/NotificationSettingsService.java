package com.hyperdata.proms.module.collaboration.notification.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.exception.CommonErrorCode;
import com.hyperdata.proms.common.ratelimit.model.RateLimitResult;
import com.hyperdata.proms.common.ratelimit.model.RateLimitTarget;
import com.hyperdata.proms.common.ratelimit.service.RateLimitService;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.TenantScoped;
import com.hyperdata.proms.common.util.ConcurrencyGuard;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.common.validation.YaviValidator;
import com.hyperdata.proms.module.collaboration.notification.constant.NotificationLimits;
import com.hyperdata.proms.module.collaboration.notification.constant.NotificationOutboxEventType;
import com.hyperdata.proms.module.collaboration.notification.constant.NotificationSettingDefaults;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationSettingsResponse;
import com.hyperdata.proms.module.collaboration.notification.dto.QuietHoursDto;
import com.hyperdata.proms.module.collaboration.notification.dto.UpdateNotificationSettingsRequest;
import com.hyperdata.proms.module.collaboration.notification.entity.NotificationOutboxEvent;
import com.hyperdata.proms.module.collaboration.notification.entity.UserPreference;
import com.hyperdata.proms.module.collaboration.notification.entity.UserPreferenceId;
import com.hyperdata.proms.module.collaboration.notification.repository.NotificationOutboxRepository;
import com.hyperdata.proms.module.collaboration.notification.repository.UserPreferenceRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@TenantScoped
public class NotificationSettingsService {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final UserPreferenceRepository userPreferenceRepository;
    private final NotificationOutboxRepository notificationOutboxRepository;
    private final RateLimitService rateLimitService;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public NotificationSettingsResponse getSettings(CurrentUser currentUser) {
        UserPreferenceId id = new UserPreferenceId(currentUser.activeTenantId(), currentUser.userId());
        return userPreferenceRepository.findById(id)
            .map(this::toResponse)
            .orElseGet(this::defaultResponse);
    }

    @Transactional
    public NotificationSettingsResponse updateSettings(
        CurrentUser currentUser,
        UpdateNotificationSettingsRequest request) {
        YaviValidator.validateAndThrow(UpdateNotificationSettingsRequest.validator(), request);

        UserPreferenceId id = new UserPreferenceId(currentUser.activeTenantId(), currentUser.userId());
        UserPreference pref = userPreferenceRepository.findById(id).orElse(null);
        if (pref != null) {
            ConcurrencyGuard.requireMatch(pref.getUpdatedAt(), () -> toResponse(pref));
        }

        NotificationSettingsResponse current = pref != null ? toResponse(pref) : defaultResponse();

        boolean sound = request.sound() != null ? request.sound() : current.sound();
        boolean desktop = request.desktop() != null ? request.desktop() : current.desktop();
        boolean muteWeekends = request.muteWeekends() != null ? request.muteWeekends() : current.muteWeekends();

        Map<String, Boolean> mergedTypes = new LinkedHashMap<>(current.types());
        if (request.types() != null) {
            mergedTypes.putAll(request.types());
        }

        QuietHoursDto currentQuiet = current.quietHours();
        QuietHoursDto mergedQuiet = request.quietHours() != null
            ? new QuietHoursDto(
                request.quietHours().enabled() != null ? request.quietHours().enabled() : currentQuiet.enabled(),
                request.quietHours().from() != null ? request.quietHours().from() : currentQuiet.from(),
                request.quietHours().to() != null ? request.quietHours().to() : currentQuiet.to())
            : currentQuiet;

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sound", sound);
        payload.put("desktop", desktop);
        payload.put("types", mergedTypes);
        payload.put("quietHours", Map.of(
            "enabled", Boolean.TRUE.equals(mergedQuiet.enabled()),
            "from", mergedQuiet.from(),
            "to", mergedQuiet.to()));
        payload.put("muteWeekends", muteWeekends);

        UserPreference target = pref != null ? pref : new UserPreference();
        target.setId(id);
        target.setNotificationSettings(writeJson(payload));
        UserPreference saved = userPreferenceRepository.saveAndFlush(target);
        return toResponse(saved);
    }

    @Transactional
    public void sendTestNotification(CurrentUser currentUser) {
        String key = NotificationLimits.TEST_RATE_LIMIT_PREFIX
            + currentUser.activeTenantId() + ":" + currentUser.userId();
        RateLimitResult result = rateLimitService.tryAcquire(new RateLimitTarget(
            key,
            NotificationLimits.TEST_RATE_LIMIT_CAPACITY,
            NotificationLimits.TEST_RATE_LIMIT_CAPACITY,
            Duration.ofMinutes(NotificationLimits.TEST_RATE_LIMIT_REFILL_MINUTES),
            0));
        if (!result.allowed()) {
            throw new BusinessException(
                CommonErrorCode.RATE_LIMIT_EXCEEDED,
                Messages.get("notification.test.rate_limited"),
                HttpStatus.TOO_MANY_REQUESTS);
        }

        NotificationOutboxEvent event = new NotificationOutboxEvent();
        event.setTenantId(currentUser.activeTenantId());
        event.setEventType(NotificationOutboxEventType.NOTIFICATION_TEST_REQUESTED);
        event.setAggregateId(currentUser.userId());
        event.setPayload("{}");
        event.setActorId(currentUser.userId());
        notificationOutboxRepository.save(event);
    }

    private NotificationSettingsResponse defaultResponse() {
        return new NotificationSettingsResponse(
            NotificationSettingDefaults.DEFAULT_SOUND,
            NotificationSettingDefaults.DEFAULT_DESKTOP,
            NotificationSettingDefaults.DEFAULT_TYPES,
            new QuietHoursDto(
                NotificationSettingDefaults.DEFAULT_QUIET_ENABLED,
                NotificationSettingDefaults.DEFAULT_QUIET_FROM,
                NotificationSettingDefaults.DEFAULT_QUIET_TO),
            NotificationSettingDefaults.DEFAULT_MUTE_WEEKENDS,
            null);
    }

    private NotificationSettingsResponse toResponse(UserPreference pref) {
        Map<String, Object> raw = parseJson(pref.getNotificationSettings());
        boolean sound = asBoolean(raw.get("sound"), NotificationSettingDefaults.DEFAULT_SOUND);
        boolean desktop = asBoolean(raw.get("desktop"), NotificationSettingDefaults.DEFAULT_DESKTOP);
        boolean muteWeekends = asBoolean(raw.get("muteWeekends"), NotificationSettingDefaults.DEFAULT_MUTE_WEEKENDS);

        Map<String, Boolean> types = new LinkedHashMap<>(NotificationSettingDefaults.DEFAULT_TYPES);
        if (raw.get("types") instanceof Map<?, ?> rawTypes) {
            rawTypes.forEach((k, v) -> {
                if (k != null && v instanceof Boolean b) {
                    types.put(String.valueOf(k), b);
                }
            });
        }

        boolean quietEnabled = NotificationSettingDefaults.DEFAULT_QUIET_ENABLED;
        String quietFrom = NotificationSettingDefaults.DEFAULT_QUIET_FROM;
        String quietTo = NotificationSettingDefaults.DEFAULT_QUIET_TO;
        if (raw.get("quietHours") instanceof Map<?, ?> rawQuiet) {
            quietEnabled = asBoolean(rawQuiet.get("enabled"), quietEnabled);
            if (rawQuiet.get("from") instanceof String s && !s.isBlank()) {
                quietFrom = s;
            }
            if (rawQuiet.get("to") instanceof String s && !s.isBlank()) {
                quietTo = s;
            }
        }

        Instant version = pref.getUpdatedAt();
        return new NotificationSettingsResponse(
            sound,
            desktop,
            types,
            new QuietHoursDto(quietEnabled, quietFrom, quietTo),
            muteWeekends,
            version);
    }

    private Map<String, Object> parseJson(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, MAP_TYPE);
        } catch (Exception ex) {
            return Map.of();
        }
    }

    private String writeJson(Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private boolean asBoolean(Object value, boolean defaultValue) {
        return value instanceof Boolean b ? b : defaultValue;
    }
}
