package com.hyperdata.proms.module.collaboration.notification.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.exception.CommonErrorCode;
import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import com.hyperdata.proms.common.exception.ValidationException;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.TenantScoped;
import com.hyperdata.proms.common.util.Lookups;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.common.validation.YaviValidator;
import com.hyperdata.proms.module.collaboration.notification.constant.ApprovalEntityType;
import com.hyperdata.proms.module.collaboration.notification.constant.NotificationDecision;
import com.hyperdata.proms.module.collaboration.notification.constant.NotificationErrorCode;
import com.hyperdata.proms.module.collaboration.notification.constant.NotificationLimits;
import com.hyperdata.proms.module.collaboration.notification.constant.NotificationType;
import com.hyperdata.proms.module.collaboration.notification.dto.DecideNotificationRequest;
import com.hyperdata.proms.module.collaboration.notification.dto.InboxFilterRequest;
import com.hyperdata.proms.module.collaboration.notification.dto.InboxMetaResponse;
import com.hyperdata.proms.module.collaboration.notification.dto.InboxPageResult;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationActorDto;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationApprovalDto;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationBoardDto;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationItemResponse;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationTaskDto;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationTypeCountDto;
import com.hyperdata.proms.module.collaboration.notification.dto.ReadAllNotificationsResponse;
import com.hyperdata.proms.module.collaboration.notification.dto.UpdateNotificationRequest;
import com.hyperdata.proms.module.collaboration.notification.entity.Notification;
import com.hyperdata.proms.module.collaboration.notification.mapper.NotificationMapper;
import com.hyperdata.proms.module.collaboration.notification.repository.NotificationRepository;
import com.hyperdata.proms.module.identity.client.contract.UserClient;
import com.hyperdata.proms.module.identity.client.dto.UserSummaryDto;
import com.hyperdata.proms.module.platform.client.contract.TenantClient;
import com.hyperdata.proms.module.platform.client.dto.TenantDetailDto;
import com.hyperdata.proms.module.work.board.constant.BoardMemberRole;
import com.hyperdata.proms.module.work.client.contract.BoardClient;
import com.hyperdata.proms.module.work.client.contract.TaskClient;
import com.hyperdata.proms.module.work.client.dto.BoardPermissionDto;
import com.hyperdata.proms.module.work.client.dto.BoardSummaryDto;
import com.hyperdata.proms.module.work.client.dto.TaskRefDto;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@TenantScoped
public class InboxService {

    private static final String TASK_ENTITY_TYPE = "task";
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final NotificationRepository notificationRepository;
    private final UserClient userClient;
    private final BoardClient boardClient;
    private final TaskClient taskClient;
    private final TenantClient tenantClient;
    private final NotificationMapper notificationMapper;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    @Transactional(readOnly = true)
    public InboxPageResult listInbox(CurrentUser currentUser, InboxFilterRequest filter) {
        InboxFilterRequest effective = filter != null
            ? filter
            : new InboxFilterRequest(null, null, null, null, null, null, null, null);
        YaviValidator.validateAndThrow(InboxFilterRequest.validator(), effective);

        int limit = effective.limit() != null ? effective.limit() : NotificationLimits.DEFAULT_LIMIT;
        String typeFilter = effective.type() != null && !NotificationType.ALL.equals(effective.type())
            ? effective.type()
            : null;
        boolean unreadOnly = Boolean.TRUE.equals(effective.unreadOnly());
        boolean snoozed = Boolean.TRUE.equals(effective.snoozed());
        String queryText = effective.q() != null && !effective.q().isBlank() ? effective.q().trim() : null;

        ZoneId zoneId = resolveTenantZone(currentUser.activeTenantId());
        Instant fromAt = effective.from() != null ? effective.from().atStartOfDay(zoneId).toInstant() : null;
        Instant toAt = effective.to() != null ? effective.to().atTime(LocalTime.MAX).atZone(zoneId).toInstant() : null;

        CursorPoint cursor = decodeCursor(effective.cursor());
        Instant now = Instant.now();

        List<Notification> rows = notificationRepository.findInboxPage(
            currentUser.userId(),
            typeFilter,
            unreadOnly,
            snoozed,
            now,
            queryText,
            fromAt,
            toAt,
            cursor != null,
            cursor != null ? cursor.createdAt() : Instant.EPOCH,
            cursor != null ? cursor.id() : new UUID(0L, 0L),
            limit + 1);

        boolean hasMore = rows.size() > limit;
        List<Notification> pageRows = hasMore ? rows.subList(0, limit) : rows;
        String nextCursor = hasMore && !pageRows.isEmpty() ? encodeCursor(pageRows.getLast()) : null;

        List<NotificationItemResponse> items = enrichNotifications(pageRows, currentUser);

        List<NotificationTypeCountDto> grouped = notificationRepository.countActiveByRecipientGroupedByType(
            currentUser.userId());
        long unreadCount = 0L;
        Map<String, Long> typeCounts = new LinkedHashMap<>();
        for (NotificationTypeCountDto dto : grouped) {
            unreadCount += dto.unreadCount();
            typeCounts.put(dto.type(), dto.unreadCount());
        }
        long snoozedCount = notificationRepository.countSnoozedByRecipient(currentUser.userId(), now);

        return new InboxPageResult(items, new InboxMetaResponse(nextCursor, unreadCount, snoozedCount, typeCounts));
    }

    @Transactional
    public NotificationItemResponse updateNotification(
        UUID notificationId,
        CurrentUser currentUser,
        UpdateNotificationRequest request) {
        YaviValidator.validateAndThrow(UpdateNotificationRequest.validator(), request);

        Notification notification = notificationRepository.findByIdAndRecipientId(notificationId, currentUser.userId())
            .orElseThrow(() -> new ResourceNotFoundException(
                NotificationErrorCode.NOTIFICATION_NOT_FOUND,
                Messages.get("inbox.error.not_found")));

        Instant now = Instant.now();
        if (request.read() != null) {
            notification.setReadAt(Boolean.TRUE.equals(request.read()) ? now : null);
        }
        if (request.archived() != null) {
            notification.setArchivedAt(Boolean.TRUE.equals(request.archived()) ? now : null);
        }
        if (request.snoozedUntil() != null) {
            notification.setSnoozedUntil(request.snoozedUntil().orElse(null));
        }

        Notification saved = notificationRepository.save(notification);
        return enrichNotifications(List.of(saved), currentUser).getFirst();
    }

    @Transactional
    public ReadAllNotificationsResponse markAllAsRead(CurrentUser currentUser) {
        int updated = notificationRepository.markAllAsReadByRecipient(currentUser.userId(), Instant.now());
        return new ReadAllNotificationsResponse(updated);
    }

    @Transactional
    public NotificationItemResponse decideNotification(
        UUID notificationId,
        CurrentUser currentUser,
        String idempotencyKey,
        DecideNotificationRequest request) {
        String normalizedKey = normalizeIdempotencyKey(idempotencyKey);
        if (normalizedKey != null) {
            NotificationItemResponse cached = readIdempotencyCache(
                currentUser.activeTenantId(), currentUser.userId(), normalizedKey);
            if (cached != null) {
                return cached;
            }
        }

        if (request == null
            || request.decision() == null
            || !NotificationDecision.ALLOWED_DECISIONS.contains(request.decision())) {
            throw new ValidationException(
                NotificationErrorCode.BR_NT_INVALID_DECISION,
                Messages.get("inbox.error.invalid_decision"),
                null,
                List.of());
        }
        if (NotificationDecision.REJECTED.equals(request.decision())
            && (request.reason() == null || request.reason().isBlank())) {
            throw new ValidationException(
                NotificationErrorCode.BR_NT_REASON_REQUIRED,
                Messages.get("inbox.error.reason_required"),
                null,
                List.of());
        }

        Notification notification = notificationRepository.findByIdAndRecipientId(notificationId, currentUser.userId())
            .orElseThrow(() -> new ResourceNotFoundException(
                NotificationErrorCode.NOTIFICATION_NOT_FOUND,
                Messages.get("inbox.error.not_found")));

        if (!NotificationType.APPROVAL.equals(notification.getType())) {
            throw new ValidationException(
                NotificationErrorCode.BR_NT_INVALID_DECISION,
                Messages.get("inbox.error.invalid_decision"),
                null,
                List.of());
        }
        if (notification.getDecision() != null) {
            throw new BusinessException(
                NotificationErrorCode.NOTIFICATION_ALREADY_DECIDED,
                Messages.get("inbox.error.already_decided"),
                HttpStatus.CONFLICT);
        }

        Map<UUID, BoardPermissionDto> boardPermissions = notification.getBoardId() != null
            ? boardClient.getPermissions(List.of(notification.getBoardId()), currentUser.userId())
            : Map.of();

        if (!canDecide(notification, currentUser, boardPermissions)) {
            throw new BusinessException(
                CommonErrorCode.FORBIDDEN,
                Messages.get("inbox.error.decision_forbidden"),
                HttpStatus.FORBIDDEN);
        }

        Instant now = Instant.now();
        notification.setDecision(request.decision());
        notification.setDecisionReason(request.reason() != null ? request.reason().trim() : null);
        notification.setDecidedAt(now);
        if (notification.getReadAt() == null) {
            notification.setReadAt(now);
        }

        Notification saved = notificationRepository.save(notification);
        NotificationItemResponse response = enrichNotifications(List.of(saved), currentUser).getFirst();

        if (normalizedKey != null) {
            writeIdempotencyCache(currentUser.activeTenantId(), currentUser.userId(), normalizedKey, response);
        }
        return response;
    }

    private List<NotificationItemResponse> enrichNotifications(List<Notification> rows, CurrentUser currentUser) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Set<UUID> actorIds = Lookups.extractIds(rows, Notification::getActorId);
        Set<UUID> boardIds = Lookups.extractIds(rows, Notification::getBoardId);
        Set<UUID> taskIds = Lookups.extractIds(
            rows.stream().filter(n -> TASK_ENTITY_TYPE.equals(n.getEntityType())).toList(),
            Notification::getEntityId);
        Set<UUID> approvalBoardIds = Lookups.extractIds(
            rows.stream()
                .filter(n -> NotificationType.APPROVAL.equals(n.getType()) && n.getBoardId() != null)
                .toList(),
            Notification::getBoardId);

        Map<UUID, UserSummaryDto> actors = actorIds.isEmpty()
            ? Map.of()
            : Lookups.toMap(userClient.findSummariesByIds(actorIds), UserSummaryDto::id);
        Map<UUID, BoardSummaryDto> boards = boardIds.isEmpty()
            ? Map.of()
            : Lookups.toMap(boardClient.findByIds(boardIds), BoardSummaryDto::id);
        Map<UUID, TaskRefDto> tasks = taskIds.isEmpty()
            ? Map.of()
            : Lookups.toMap(taskClient.findRefsByIds(taskIds), TaskRefDto::id);
        Map<UUID, BoardPermissionDto> permissions = approvalBoardIds.isEmpty()
            ? Map.of()
            : boardClient.getPermissions(approvalBoardIds, currentUser.userId());

        return rows.stream().map(n -> {
            UserSummaryDto actorSummary = n.getActorId() != null ? actors.get(n.getActorId()) : null;
            NotificationActorDto actorDto = actorSummary != null
                ? new NotificationActorDto(actorSummary.id(), actorSummary.name())
                : null;

            BoardSummaryDto boardSummary = n.getBoardId() != null ? boards.get(n.getBoardId()) : null;
            NotificationBoardDto boardDto = boardSummary != null
                ? new NotificationBoardDto(boardSummary.id(), boardSummary.key(), boardSummary.name())
                : null;

            TaskRefDto taskRef = TASK_ENTITY_TYPE.equals(n.getEntityType()) ? tasks.get(n.getEntityId()) : null;
            NotificationTaskDto taskDto = taskRef != null
                ? new NotificationTaskDto(taskRef.id(), taskRef.key(), taskRef.title())
                : null;

            Map<String, Object> payloadMap = parsePayload(n.getPayload());
            String text = asString(payloadMap.get("text"));
            String snippet = asString(payloadMap.get("snippet"));
            int groupCount = asInt(payloadMap.get("groupCount"), 1);

            NotificationApprovalDto approvalDto = NotificationType.APPROVAL.equals(n.getType())
                ? new NotificationApprovalDto(
                    n.getEntityType(),
                    n.getEntityId(),
                    n.getDecision() == null && canDecide(n, currentUser, permissions),
                    n.getDecision(),
                    n.getDecisionReason())
                : null;

            return notificationMapper.toItemResponse(
                n, actorDto, boardDto, taskDto, text, snippet, groupCount, approvalDto);
        }).toList();
    }

    private boolean canDecide(
        Notification notification,
        CurrentUser currentUser,
        Map<UUID, BoardPermissionDto> boardPermissions) {
        String workspaceRole = currentUser.workspaceRole() != null ? currentUser.workspaceRole().toLowerCase() : "";
        boolean isWorkspaceOwner = ApprovalEntityType.WORKSPACE_ROLE_OWNER.equals(workspaceRole);
        boolean isWorkspaceFinance = ApprovalEntityType.WORKSPACE_ROLE_FINANCE.equals(workspaceRole);
        BoardPermissionDto boardPermission = notification.getBoardId() != null
            ? boardPermissions.get(notification.getBoardId())
            : null;
        String boardRole = boardPermission != null && boardPermission.role() != null
            ? boardPermission.role().toLowerCase()
            : "";

        return switch (notification.getEntityType()) {
            case ApprovalEntityType.EXPENSE -> isWorkspaceOwner || isWorkspaceFinance;
            case ApprovalEntityType.TIMESHEET -> isWorkspaceOwner || BoardMemberRole.PM.equals(boardRole);
            case ApprovalEntityType.DELIVERABLE -> BoardMemberRole.ADMIN.equals(boardRole)
                || BoardMemberRole.PM.equals(boardRole)
                || BoardMemberRole.GUEST.equals(boardRole);
            default -> isWorkspaceOwner;
        };
    }

    private ZoneId resolveTenantZone(UUID tenantId) {
        try {
            TenantDetailDto detail = tenantClient.getTenantDetail(tenantId).orElse(null);
            if (detail != null && detail.timezone() != null && !detail.timezone().isBlank()) {
                return ZoneId.of(detail.timezone());
            }
        } catch (Exception ex) {
            log.debug("Fallback to UTC timezone for tenant {}", tenantId, ex);
        }
        return ZoneOffset.UTC;
    }

    private CursorPoint decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String decoded = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = decoded.split("\\|", 2);
            if (parts.length != 2) {
                throw new IllegalArgumentException("Malformed cursor");
            }
            Instant createdAt = Instant.parse(parts[0]);
            UUID id = UUID.fromString(parts[1]);
            return new CursorPoint(createdAt, id);
        } catch (Exception ex) {
            throw new ValidationException(
                CommonErrorCode.VALIDATION,
                Messages.get("inbox.error.invalid_cursor"),
                null,
                List.of());
        }
    }

    private String encodeCursor(Notification last) {
        String raw = last.getCreatedAt().toString() + "|" + last.getId();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private Map<String, Object> parsePayload(String payloadJson) {
        if (payloadJson == null || payloadJson.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(payloadJson, MAP_TYPE);
        } catch (Exception ex) {
            return Map.of();
        }
    }

    private String asString(Object value) {
        return value != null ? String.valueOf(value) : null;
    }

    private int asInt(Object value, int defaultValue) {
        if (value instanceof Number num) {
            return num.intValue();
        }
        return defaultValue;
    }

    private String normalizeIdempotencyKey(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        String trimmed = key.trim();
        if (trimmed.length() < NotificationLimits.IDEMPOTENCY_KEY_MIN
            || trimmed.length() > NotificationLimits.IDEMPOTENCY_KEY_MAX) {
            return null;
        }
        return trimmed;
    }

    private NotificationItemResponse readIdempotencyCache(UUID tenantId, UUID userId, String key) {
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null) {
            return null;
        }
        try {
            String cached = redis.opsForValue().get(buildIdempotencyCacheKey(tenantId, userId, key));
            if (cached == null || cached.isBlank()) {
                return null;
            }
            return objectMapper.readValue(cached, NotificationItemResponse.class);
        } catch (Exception ex) {
            log.warn("Failed reading notification decision idempotency cache", ex);
            return null;
        }
    }

    private void writeIdempotencyCache(
        UUID tenantId,
        UUID userId,
        String key,
        NotificationItemResponse response) {
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(response);
            redis.opsForValue()
                .set(
                    buildIdempotencyCacheKey(tenantId, userId, key),
                    json,
                    Duration.ofHours(24));
        } catch (Exception ex) {
            log.warn("Failed writing notification decision idempotency cache", ex);
        }
    }

    private String buildIdempotencyCacheKey(UUID tenantId, UUID userId, String key) {
        return NotificationLimits.DECISION_IDEMPOTENCY_PREFIX + tenantId + ":" + userId + ":" + key;
    }

    private record CursorPoint(Instant createdAt, UUID id) {
    }
}
