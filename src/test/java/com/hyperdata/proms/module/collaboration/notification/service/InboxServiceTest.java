package com.hyperdata.proms.module.collaboration.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import com.hyperdata.proms.common.exception.ValidationException;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.collaboration.notification.constant.ApprovalEntityType;
import com.hyperdata.proms.module.collaboration.notification.constant.NotificationDecision;
import com.hyperdata.proms.module.collaboration.notification.constant.NotificationType;
import com.hyperdata.proms.module.collaboration.notification.dto.DecideNotificationRequest;
import com.hyperdata.proms.module.collaboration.notification.dto.InboxFilterRequest;
import com.hyperdata.proms.module.collaboration.notification.dto.InboxPageResult;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationItemResponse;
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
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
@DisplayName("InboxService Unit Tests")
class InboxServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private UserClient userClient;

    @Mock
    private BoardClient boardClient;

    @Mock
    private TaskClient taskClient;

    @Mock
    private TenantClient tenantClient;

    @Mock
    private ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private final NotificationMapper notificationMapper = Mappers.getMapper(NotificationMapper.class);
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    private InboxService inboxService;
    private UUID tenantId;
    private UUID userId;
    private CurrentUser currentUser;

    @BeforeEach
    void setUp() {
        inboxService = new InboxService(
            notificationRepository,
            userClient,
            boardClient,
            taskClient,
            tenantClient,
            notificationMapper,
            objectMapper,
            redisTemplateProvider);
        tenantId = UUID.randomUUID();
        userId = UUID.randomUUID();
        currentUser = new CurrentUser(userId, "user@acme.id", tenantId, "owner", 1L);
    }

    @Test
    @DisplayName("GIVEN inbox rows exceeding limit WHEN listInbox THEN enriches batch lookups and encodes nextCursor")
    void givenInboxRowsExceedingLimit_whenListInbox_thenEnrichesAndEncodesCursor() {
        UUID actorId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();

        Notification n1 = buildNotification(UUID.randomUUID(), NotificationType.MENTION, "task", taskId, actorId,
            boardId);
        Notification n2 = buildNotification(UUID.randomUUID(), NotificationType.DUE, "task", taskId, actorId, boardId);

        given(tenantClient.getTenantDetail(tenantId))
            .willReturn(Optional.of(new TenantDetailDto(tenantId, "acme", "Acme", "active", "Asia/Jakarta")));
        given(notificationRepository.findInboxPage(
            eq(userId), any(), anyBoolean(), anyBoolean(), any(), any(), any(), any(), anyBoolean(), any(), any(),
            eq(2)))
            .willReturn(List.of(n1, n2));
        given(userClient.findSummariesByIds(Set.of(actorId)))
            .willReturn(List.of(new UserSummaryDto(actorId, "Budi", "budi@acme.id", "https://avatar")));
        given(boardClient.findByIds(Set.of(boardId)))
            .willReturn(List.of(new BoardSummaryDto(boardId, "PRJ", "Project Alpha", "active")));
        given(taskClient.findRefsByIds(Set.of(taskId)))
            .willReturn(List.of(new TaskRefDto(taskId, "PRJ-1", "Setup Inbox")));
        given(notificationRepository.countActiveByRecipientGroupedByType(userId))
            .willReturn(List.of(new NotificationTypeCountDto(NotificationType.MENTION, 2L, 3L)));
        given(notificationRepository.countSnoozedByRecipient(eq(userId), any())).willReturn(1L);

        InboxPageResult result = inboxService.listInbox(
            currentUser, new InboxFilterRequest("all", null, null, null, null, null, null, 1));

        assertThat(result.items()).hasSize(1);
        NotificationItemResponse item = result.items().getFirst();
        assertThat(item.actor().fullName()).isEqualTo("Budi");
        assertThat(item.board().key()).isEqualTo("PRJ");
        assertThat(item.task().key()).isEqualTo("PRJ-1");
        assertThat(result.meta().nextCursor()).isNotBlank();
        assertThat(result.meta().unreadCount()).isEqualTo(2L);
        assertThat(result.meta().snoozedCount()).isEqualTo(1L);
    }

    @Test
    @DisplayName("GIVEN invalid cursor WHEN listInbox THEN throws ValidationException")
    void givenInvalidCursor_whenListInbox_thenThrowsValidationException() {
        given(tenantClient.getTenantDetail(tenantId)).willReturn(Optional.empty());

        assertThatThrownBy(() -> inboxService.listInbox(
            currentUser, new InboxFilterRequest(null, null, null, null, null, null, "not-valid-base64!", 20)))
            .isInstanceOf(ValidationException.class);
    }

    @Test
    @DisplayName("GIVEN snoozed notification WHEN updateNotification with Optional.empty snoozedUntil THEN clears snooze")
    void givenSnoozedNotification_whenUpdateWithEmptySnooze_thenClearsSnooze() {
        UUID notifId = UUID.randomUUID();
        Notification notification = buildNotification(notifId, NotificationType.MENTION, "task", UUID.randomUUID(),
            null, null);
        notification.setSnoozedUntil(Instant.now().plusSeconds(3600));

        given(notificationRepository.findByIdAndRecipientId(notifId, userId)).willReturn(Optional.of(notification));
        given(notificationRepository.save(any(Notification.class))).willAnswer(inv -> inv.getArgument(0));

        NotificationItemResponse updated = inboxService.updateNotification(
            notifId, currentUser, new UpdateNotificationRequest(true, null, Optional.empty()));

        assertThat(updated.read()).isTrue();
        assertThat(updated.snoozedUntil()).isNull();
    }

    @Test
    @DisplayName("GIVEN missing notification WHEN updateNotification THEN throws ResourceNotFoundException")
    void givenMissingNotification_whenUpdateNotification_thenThrowsNotFound() {
        UUID notifId = UUID.randomUUID();
        given(notificationRepository.findByIdAndRecipientId(notifId, userId)).willReturn(Optional.empty());

        assertThatThrownBy(() -> inboxService.updateNotification(
            notifId, currentUser, new UpdateNotificationRequest(true, null, null)))
            .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("GIVEN recipient WHEN markAllAsRead THEN returns updatedCount")
    void givenRecipient_whenMarkAllAsRead_thenReturnsUpdatedCount() {
        given(notificationRepository.markAllAsReadByRecipient(eq(userId), any())).willReturn(7);

        ReadAllNotificationsResponse response = inboxService.markAllAsRead(currentUser);

        assertThat(response.updatedCount()).isEqualTo(7);
    }

    @Test
    @DisplayName("GIVEN deliverable approval and viewer role WHEN decideNotification THEN throws FORBIDDEN")
    void givenDeliverableApprovalAndViewerRole_whenDecide_thenThrowsForbidden() {
        UUID notifId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        CurrentUser memberUser = new CurrentUser(userId, "member@acme.id", tenantId, "member", 2L);
        Notification notification = buildNotification(
            notifId, NotificationType.APPROVAL, ApprovalEntityType.DELIVERABLE, UUID.randomUUID(), null, boardId);

        given(notificationRepository.findByIdAndRecipientId(notifId, userId)).willReturn(Optional.of(notification));
        given(boardClient.getPermissions(List.of(boardId), userId))
            .willReturn(
                Map.of(boardId, new BoardPermissionDto(boardId, userId, BoardMemberRole.VIEWER, false, "active")));

        assertThatThrownBy(() -> inboxService.decideNotification(
            notifId, memberUser, null, new DecideNotificationRequest(NotificationDecision.APPROVED, null)))
            .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("GIVEN valid expense approval WHEN decideNotification THEN updates notification and caches idempotency")
    void givenValidExpenseApproval_whenDecide_thenUpdatesAndCaches() throws Exception {
        UUID notifId = UUID.randomUUID();
        Notification notification = buildNotification(
            notifId, NotificationType.APPROVAL, ApprovalEntityType.EXPENSE, UUID.randomUUID(), null, null);

        given(redisTemplateProvider.getIfAvailable()).willReturn(redisTemplate);
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        given(valueOperations.get(any())).willReturn(null);
        given(notificationRepository.findByIdAndRecipientId(notifId, userId)).willReturn(Optional.of(notification));
        given(notificationRepository.save(any(Notification.class))).willAnswer(inv -> inv.getArgument(0));

        NotificationItemResponse response = inboxService.decideNotification(
            notifId, currentUser, "idem-key-12345",
            new DecideNotificationRequest(NotificationDecision.APPROVED, "Looks good"));

        assertThat(response.approval().decision()).isEqualTo(NotificationDecision.APPROVED);
        assertThat(response.read()).isTrue();
        verify(valueOperations).set(any(), any(), any(Duration.class));
    }

    private Notification buildNotification(
        UUID id,
        String type,
        String entityType,
        UUID entityId,
        UUID actorId,
        UUID boardId) {
        Notification n = new Notification();
        n.setId(id);
        n.setTenantId(tenantId);
        n.setRecipientId(userId);
        n.setActorId(actorId);
        n.setBoardId(boardId);
        n.setType(type);
        n.setEntityType(entityType);
        n.setEntityId(entityId);
        n.setPayload("{\"text\":\"Test notification\",\"snippet\":\"Details\",\"groupCount\":1}");
        n.setCreatedAt(Instant.now());
        return n;
    }
}
