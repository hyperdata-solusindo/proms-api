package com.hyperdata.proms.module.work.comment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.identity.client.contract.UserClient;
import com.hyperdata.proms.module.identity.client.dto.UserSummaryDto;
import com.hyperdata.proms.module.work.board.constant.BoardMemberRole;
import com.hyperdata.proms.module.work.board.constant.BoardStatus;
import com.hyperdata.proms.module.work.client.contract.BoardClient;
import com.hyperdata.proms.module.work.client.dto.BoardPermissionDto;
import com.hyperdata.proms.module.work.client.dto.BoardSummaryDto;
import com.hyperdata.proms.module.work.comment.constant.CommentErrorCode;
import com.hyperdata.proms.module.work.comment.constant.CommentVisibility;
import com.hyperdata.proms.module.work.comment.dto.CommentCursorResponse;
import com.hyperdata.proms.module.work.comment.dto.CommentResponse;
import com.hyperdata.proms.module.work.comment.dto.CreateCommentRequest;
import com.hyperdata.proms.module.work.comment.entity.Comment;
import com.hyperdata.proms.module.work.comment.entity.CommentOutboxEvent;
import com.hyperdata.proms.module.work.comment.mapper.CommentMapper;
import com.hyperdata.proms.module.work.comment.repository.CommentMentionRepository;
import com.hyperdata.proms.module.work.comment.repository.CommentOutboxRepository;
import com.hyperdata.proms.module.work.comment.repository.CommentRepository;
import com.hyperdata.proms.module.work.task.entity.Task;
import com.hyperdata.proms.module.work.task.repository.TaskActivityRepository;
import com.hyperdata.proms.module.work.task.repository.TaskRepository;
import jakarta.persistence.EntityManager;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Limit;

@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

    @Mock
    private CommentRepository commentRepository;
    @Mock
    private CommentMentionRepository commentMentionRepository;
    @Mock
    private CommentOutboxRepository commentOutboxRepository;
    @Mock
    private TaskRepository taskRepository;
    @Mock
    private TaskActivityRepository taskActivityRepository;
    @Mock
    private BoardClient boardClient;
    @Mock
    private UserClient userClient;
    @Mock
    private EntityManager entityManager;

    private final CommentMapper commentMapper = Mappers.getMapper(CommentMapper.class);
    private CommentService commentService;

    private UUID tenantId;
    private UUID userId;
    private CurrentUser currentUser;

    @BeforeEach
    void setUp() {
        commentService = new CommentService(
            commentRepository,
            commentMentionRepository,
            commentOutboxRepository,
            taskRepository,
            taskActivityRepository,
            commentMapper,
            boardClient,
            userClient,
            entityManager);
        tenantId = UUID.randomUUID();
        userId = UUID.randomUUID();
        currentUser = new CurrentUser(userId, "user@proms.co.id", tenantId, "member", 1L);
    }

    @Test
    @DisplayName("GIVEN guest on shared task WHEN listComments THEN queries client visibility only")
    void givenGuestOnSharedTask_whenListComments_thenFiltersClientVisibility() {
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        UUID commentId = UUID.randomUUID();

        Task task = activeTask(taskId, boardId, true);
        Comment comment = new Comment();
        comment.setId(commentId);
        comment.setTenantId(tenantId);
        comment.setTaskId(taskId);
        comment.setAuthorId(userId);
        comment.setBody("{\"type\":\"doc\"}");
        comment.setBodyText("Halo klien");
        comment.setVisibility(CommentVisibility.CLIENT);
        comment.setCreatedAt(Instant.now());
        comment.setUpdatedAt(Instant.now());

        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(task));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.GUEST, false, BoardStatus.ACTIVE)));
        given(commentRepository.findLatestVisibleByTaskId(eq(taskId), eq(true), eq(CommentVisibility.CLIENT),
            any(Limit.class)))
            .willReturn(List.of(comment));
        given(commentMentionRepository.findByCommentIds(Set.of(commentId))).willReturn(List.of());
        given(userClient.findSummariesByIds(Set.of(userId)))
            .willReturn(List.of(new UserSummaryDto(userId, "Guest User", "guest@proms.co.id", null)));

        CommentCursorResponse<CommentResponse> result = commentService.listComments(taskId, currentUser, null, 20);

        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().visibility()).isEqualTo(CommentVisibility.CLIENT);
    }

    @Test
    @DisplayName("GIVEN viewer WHEN createComment THEN throws FORBIDDEN_TASK_COMMENT")
    void givenViewer_whenCreateComment_thenThrowsForbidden() {
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        CreateCommentRequest req = new CreateCommentRequest(
            Map.of("type", "doc", "content", List.of(Map.of("type", "paragraph",
                "content", List.of(Map.of("type", "text", "text", "Hai"))))),
            CommentVisibility.INTERNAL);

        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(activeTask(taskId, boardId, false)));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.VIEWER, false, BoardStatus.ACTIVE)));

        assertThatThrownBy(() -> commentService.createComment(taskId, currentUser, req))
            .isInstanceOf(BusinessException.class)
            .satisfies(ex -> assertThat(((BusinessException) ex).getCode())
                .isEqualTo(CommentErrorCode.FORBIDDEN_TASK_COMMENT));
    }

    @Test
    @DisplayName("GIVEN guest sending internal visibility WHEN createComment THEN throws FORBIDDEN_INTERNAL_COMMENT")
    void givenGuestSendingInternal_whenCreateComment_thenThrowsForbiddenInternal() {
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        CreateCommentRequest req = new CreateCommentRequest(
            Map.of("type", "doc", "content", List.of(Map.of("type", "paragraph",
                "content", List.of(Map.of("type", "text", "text", "Hai"))))),
            CommentVisibility.INTERNAL);

        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(activeTask(taskId, boardId, true)));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.GUEST, false, BoardStatus.ACTIVE)));

        assertThatThrownBy(() -> commentService.createComment(taskId, currentUser, req))
            .isInstanceOf(BusinessException.class)
            .satisfies(ex -> assertThat(((BusinessException) ex).getCode())
                .isEqualTo(CommentErrorCode.FORBIDDEN_INTERNAL_COMMENT));
    }

    @Test
    @DisplayName("GIVEN valid member comment with mention and #NB-12 WHEN createComment THEN saves comment, mentions, activity, and outbox")
    void givenValidCommentWithMentionAndRef_whenCreateComment_thenPersistsAll() {
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        UUID mentionedUserId = UUID.randomUUID();
        UUID refTaskId = UUID.randomUUID();
        UUID commentId = UUID.randomUUID();

        CreateCommentRequest req = new CreateCommentRequest(
            Map.of("type", "doc", "content", List.of(Map.of("type", "paragraph", "content", List.of(
                Map.of("type", "mention", "attrs", Map.of("id", mentionedUserId.toString(), "label", "Fariz")),
                Map.of("type", "text", "text", " cek #NB-12"))))),
            null);

        Task refTask = activeTask(refTaskId, boardId, false);
        refTask.setNumber(12);

        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(activeTask(taskId, boardId, false)));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.MEMBER, false, BoardStatus.ACTIVE)));
        given(boardClient.findMemberUserIds(boardId)).willReturn(Set.of(userId, mentionedUserId));
        given(taskRepository.findActiveByNumber(12)).willReturn(List.of(refTask));
        given(boardClient.findByIds(Set.of(boardId)))
            .willReturn(List.of(new BoardSummaryDto(boardId, "NB", "Nusa Bioscience", BoardStatus.ACTIVE)));
        given(commentRepository.saveAndFlush(any(Comment.class))).willAnswer(inv -> {
            Comment c = inv.getArgument(0);
            c.setId(commentId);
            c.setCreatedAt(Instant.now());
            c.setUpdatedAt(Instant.now());
            return c;
        });
        given(userClient.findSummariesByIds(Set.of(userId, mentionedUserId))).willReturn(List.of(
            new UserSummaryDto(userId, "Rina A", "rina@proms.co.id", null),
            new UserSummaryDto(mentionedUserId, "Fariz", "fariz@proms.co.id", null)));

        CommentResponse response = commentService.createComment(taskId, currentUser, req);

        assertThat(response.id()).isEqualTo(commentId);
        assertThat(response.visibility()).isEqualTo(CommentVisibility.INTERNAL);
        assertThat(response.bodyText()).isEqualTo("@Fariz cek #NB-12");
        assertThat(response.mentions()).hasSize(1);
        verify(commentMentionRepository).saveAll(anyCollection());
        verify(taskActivityRepository).save(any());
        ArgumentCaptor<CommentOutboxEvent> outboxCaptor = ArgumentCaptor.forClass(CommentOutboxEvent.class);
        verify(commentOutboxRepository).save(outboxCaptor.capture());
        assertThat(outboxCaptor.getValue().getEventType()).isEqualTo("CommentAdded");
    }

    private Task activeTask(UUID taskId, UUID boardId, boolean sharedWithClient) {
        Task task = new Task();
        task.setId(taskId);
        task.setTenantId(tenantId);
        task.setBoardId(boardId);
        task.setSharedWithClient(sharedWithClient);
        return task;
    }
}
