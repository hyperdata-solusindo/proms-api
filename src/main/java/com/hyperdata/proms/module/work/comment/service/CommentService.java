package com.hyperdata.proms.module.work.comment.service;

import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.exception.CommonErrorCode;
import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.TenantScoped;
import com.hyperdata.proms.common.util.Lookups;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.identity.client.contract.UserClient;
import com.hyperdata.proms.module.identity.client.dto.UserSummaryDto;
import com.hyperdata.proms.module.work.board.constant.BoardMemberRole;
import com.hyperdata.proms.module.work.board.constant.BoardStatus;
import com.hyperdata.proms.module.work.client.contract.BoardClient;
import com.hyperdata.proms.module.work.client.dto.BoardPermissionDto;
import com.hyperdata.proms.module.work.client.dto.BoardSummaryDto;
import com.hyperdata.proms.module.work.client.dto.TaskUserDto;
import com.hyperdata.proms.module.work.comment.constant.CommentErrorCode;
import com.hyperdata.proms.module.work.comment.constant.CommentLimits;
import com.hyperdata.proms.module.work.comment.constant.CommentOutboxEventType;
import com.hyperdata.proms.module.work.comment.constant.CommentVisibility;
import com.hyperdata.proms.module.work.comment.dto.CommentCursorResponse;
import com.hyperdata.proms.module.work.comment.dto.CommentResponse;
import com.hyperdata.proms.module.work.comment.dto.CreateCommentRequest;
import com.hyperdata.proms.module.work.comment.entity.Comment;
import com.hyperdata.proms.module.work.comment.entity.CommentMention;
import com.hyperdata.proms.module.work.comment.entity.CommentOutboxEvent;
import com.hyperdata.proms.module.work.comment.mapper.CommentMapper;
import com.hyperdata.proms.module.work.comment.repository.CommentMentionRepository;
import com.hyperdata.proms.module.work.comment.repository.CommentOutboxRepository;
import com.hyperdata.proms.module.work.comment.repository.CommentRepository;
import com.hyperdata.proms.module.work.task.constant.TaskActivityAction;
import com.hyperdata.proms.module.work.task.entity.Task;
import com.hyperdata.proms.module.work.task.entity.TaskActivities;
import com.hyperdata.proms.module.work.task.repository.TaskActivityRepository;
import com.hyperdata.proms.module.work.task.repository.TaskRepository;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@TenantScoped
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CommentService {

    private static final int INITIALS_SINGLE_WORD_LENGTH = 2;

    private final CommentRepository commentRepository;
    private final CommentMentionRepository commentMentionRepository;
    private final CommentOutboxRepository commentOutboxRepository;
    private final TaskRepository taskRepository;
    private final TaskActivityRepository taskActivityRepository;
    private final CommentMapper commentMapper;
    private final BoardClient boardClient;
    private final UserClient userClient;
    private final EntityManager entityManager;

    public CommentCursorResponse<CommentResponse> listComments(
        UUID taskId,
        CurrentUser currentUser,
        String cursor,
        Integer limit) {
        Task task = findActiveTask(taskId);
        BoardPermissionDto permission = resolveReadPermission(task, currentUser.userId());
        boolean guestOnly = !permission.isOwner() && BoardMemberRole.GUEST.equalsIgnoreCase(permission.role());

        int size = resolveLimit(limit);
        Limit fetchLimit = Limit.of(size + 1);
        DecodedCursor decodedCursor = decodeCursor(cursor);

        List<Comment> rows = decodedCursor == null
            ? commentRepository.findLatestVisibleByTaskId(taskId, guestOnly, CommentVisibility.CLIENT, fetchLimit)
            : commentRepository.findOlderVisibleByTaskId(
                taskId, guestOnly, CommentVisibility.CLIENT, decodedCursor.createdAt(), decodedCursor.id(), fetchLimit);

        boolean hasMore = rows.size() > size;
        List<Comment> pageRows = hasMore ? rows.subList(0, size) : rows;
        if (pageRows.isEmpty()) {
            return new CommentCursorResponse<>(List.of(), null);
        }

        Set<UUID> commentIds = Lookups.extractIds(pageRows, Comment::getId);
        List<CommentMention> mentions = commentMentionRepository.findByCommentIds(commentIds);
        Map<UUID, List<UUID>> mentionUserIdsByComment = Lookups.groupingBy(
            mentions.stream().filter(m -> m.getUserId() != null).toList(),
            CommentMention::getCommentId,
            CommentMention::getUserId);

        Set<UUID> userIds = new LinkedHashSet<>();
        pageRows.forEach(c -> userIds.add(c.getAuthorId()));
        mentions.stream().map(CommentMention::getUserId).filter(Objects::nonNull).forEach(userIds::add);
        Map<UUID, TaskUserDto> users = loadUsers(userIds);

        List<CommentResponse> items = pageRows.stream().map(comment -> {
            List<TaskUserDto> mentionUsers = mentionUserIdsByComment
                .getOrDefault(comment.getId(), List.of())
                .stream()
                .map(users::get)
                .filter(Objects::nonNull)
                .toList();
            return commentMapper.toResponse(comment, users.get(comment.getAuthorId()), mentionUsers);
        }).toList();

        Comment last = pageRows.getLast();
        String nextCursor = hasMore ? encodeCursor(last.getCreatedAt(), last.getId()) : null;
        return new CommentCursorResponse<>(items, nextCursor);
    }

    @Transactional
    public CommentResponse createComment(UUID taskId, CurrentUser currentUser, CreateCommentRequest request) {
        UUID userId = currentUser.userId();
        UUID tenantId = currentUser.activeTenantId();
        Task task = findActiveTask(taskId);
        BoardPermissionDto permission = resolveReadPermission(task, userId);

        if (BoardStatus.ARCHIVED.equalsIgnoreCase(permission.boardStatus())) {
            throw new BusinessException(
                CommonErrorCode.BOARD_ARCHIVED,
                Messages.get("task.error.board_archived"),
                HttpStatus.CONFLICT);
        }

        String effectiveVisibility = resolveWriteVisibility(permission, request.visibility());
        TipTapContentExtractor.ExtractedContent extracted = TipTapContentExtractor.extract(request.body());
        if (extracted.bodyText().isBlank() || extracted.bodyText().length() > CommentLimits.MAX_BODY_TEXT_LENGTH) {
            throw new BusinessException(
                CommonErrorCode.VALIDATION,
                Messages.get("comment.error.empty_body"));
        }

        Comment comment = new Comment();
        comment.setTenantId(tenantId);
        comment.setTaskId(taskId);
        comment.setAuthorId(userId);
        comment.setBody(commentMapper.mapToJson(request.body()));
        comment.setBodyText(extracted.bodyText());
        comment.setVisibility(effectiveVisibility);

        comment = commentRepository.saveAndFlush(comment);
        entityManager.refresh(comment);

        Set<UUID> validMentionUserIds = filterBoardMembers(task.getBoardId(), extracted.mentionUserIds());
        Set<UUID> referencedTaskIds = resolveReferencedTasks(extracted.taskReferences());

        List<CommentMention> mentionEntities = new ArrayList<>();
        for (UUID mentionUserId : validMentionUserIds) {
            CommentMention mention = new CommentMention();
            mention.setTenantId(tenantId);
            mention.setCommentId(comment.getId());
            mention.setUserId(mentionUserId);
            mentionEntities.add(mention);
        }
        for (UUID refTaskId : referencedTaskIds) {
            CommentMention mention = new CommentMention();
            mention.setTenantId(tenantId);
            mention.setCommentId(comment.getId());
            mention.setReferencedTask(refTaskId);
            mentionEntities.add(mention);
        }
        if (!mentionEntities.isEmpty()) {
            commentMentionRepository.saveAll(mentionEntities);
        }

        TaskActivities activity = new TaskActivities();
        activity.setTenantId(tenantId);
        activity.setTaskId(taskId);
        activity.setActorId(userId);
        activity.setAction(TaskActivityAction.COMMENTED);
        taskActivityRepository.save(activity);

        Map<String, Object> outboxPayload = new LinkedHashMap<>();
        outboxPayload.put("commentId", comment.getId().toString());
        outboxPayload.put("taskId", taskId.toString());
        outboxPayload.put("boardId", task.getBoardId().toString());
        outboxPayload.put("visibility", effectiveVisibility);
        outboxPayload.put("mentionUserIds", validMentionUserIds.stream().map(UUID::toString).toList());

        CommentOutboxEvent outboxEvent = new CommentOutboxEvent();
        outboxEvent.setTenantId(tenantId);
        outboxEvent.setEventType(CommentOutboxEventType.COMMENT_ADDED);
        outboxEvent.setAggregateId(comment.getId());
        outboxEvent.setPayload(commentMapper.mapToJson(outboxPayload));
        outboxEvent.setActorId(userId);
        commentOutboxRepository.save(outboxEvent);

        Set<UUID> userIds = new LinkedHashSet<>(validMentionUserIds);
        userIds.add(userId);
        Map<UUID, TaskUserDto> users = loadUsers(userIds);
        List<TaskUserDto> mentionUsers = validMentionUserIds.stream()
            .map(users::get)
            .filter(Objects::nonNull)
            .toList();

        return commentMapper.toResponse(comment, users.get(userId), mentionUsers);
    }

    private Task findActiveTask(UUID taskId) {
        return taskRepository.findActiveById(taskId)
            .orElseThrow(() -> new ResourceNotFoundException(
                CommonErrorCode.TASK_NOT_FOUND,
                Messages.get("task.error.not_found")));
    }

    private BoardPermissionDto resolveReadPermission(Task task, UUID userId) {
        BoardPermissionDto permission = boardClient.getPermission(task.getBoardId(), userId)
            .orElseThrow(() -> new ResourceNotFoundException(
                CommonErrorCode.TASK_NOT_FOUND,
                Messages.get("task.error.not_found")));
        if (!permission.isOwner()
            && BoardMemberRole.GUEST.equalsIgnoreCase(permission.role())
            && !task.isSharedWithClient()) {
            throw new ResourceNotFoundException(
                CommonErrorCode.TASK_NOT_FOUND,
                Messages.get("task.error.not_found"));
        }
        return permission;
    }

    private static String resolveWriteVisibility(BoardPermissionDto permission, String requestedVisibility) {
        if (!permission.isOwner() && BoardMemberRole.VIEWER.equalsIgnoreCase(permission.role())) {
            throw new BusinessException(
                CommentErrorCode.FORBIDDEN_TASK_COMMENT,
                Messages.get("comment.error.forbidden"),
                HttpStatus.FORBIDDEN);
        }
        if (!permission.isOwner() && BoardMemberRole.GUEST.equalsIgnoreCase(permission.role())) {
            if (requestedVisibility != null && !CommentVisibility.CLIENT.equals(requestedVisibility)) {
                throw new BusinessException(
                    CommentErrorCode.FORBIDDEN_INTERNAL_COMMENT,
                    Messages.get("comment.error.internal_forbidden"),
                    HttpStatus.FORBIDDEN);
            }
            return CommentVisibility.CLIENT;
        }
        return requestedVisibility != null ? requestedVisibility : CommentVisibility.INTERNAL;
    }

    private Set<UUID> filterBoardMembers(UUID boardId, Set<UUID> candidateUserIds) {
        if (candidateUserIds.isEmpty()) {
            return Set.of();
        }
        Set<UUID> boardMembers = boardClient.findMemberUserIds(boardId);
        Set<UUID> filtered = new LinkedHashSet<>();
        for (UUID candidate : candidateUserIds) {
            if (boardMembers.contains(candidate)) {
                filtered.add(candidate);
            }
        }
        return filtered;
    }

    private Set<UUID> resolveReferencedTasks(Set<TipTapContentExtractor.TaskReferenceToken> tokens) {
        if (tokens.isEmpty()) {
            return Set.of();
        }
        Set<Integer> numbers = new LinkedHashSet<>();
        tokens.forEach(t -> numbers.add(t.number()));
        List<Task> candidates = new ArrayList<>();
        for (Integer number : numbers) {
            candidates.addAll(taskRepository.findActiveByNumber(number));
        }
        if (candidates.isEmpty()) {
            return Set.of();
        }
        Set<UUID> boardIds = Lookups.extractIds(candidates, Task::getBoardId);
        Map<UUID, String> boardKeys = Lookups.toMap(
            boardClient.findByIds(boardIds),
            BoardSummaryDto::id,
            BoardSummaryDto::key);

        Set<UUID> resolved = new LinkedHashSet<>();
        for (Task candidate : candidates) {
            String key = boardKeys.get(candidate.getBoardId());
            if (key != null && candidate.getNumber() != null
                && tokens.contains(new TipTapContentExtractor.TaskReferenceToken(key, candidate.getNumber()))) {
                resolved.add(candidate.getId());
            }
        }
        return resolved;
    }

    private Map<UUID, TaskUserDto> loadUsers(Set<UUID> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return Lookups.toMap(
            userClient.findSummariesByIds(userIds),
            UserSummaryDto::id,
            u -> new TaskUserDto(u.id(), u.name(), initials(u.name()), u.avatarUrl()));
    }

    private static int resolveLimit(Integer limit) {
        if (limit == null) {
            return CommentLimits.DEFAULT_PAGE_SIZE;
        }
        return Math.clamp(limit, 1, CommentLimits.MAX_PAGE_SIZE);
    }

    private record DecodedCursor(Instant createdAt, UUID id) {
    }

    private static DecodedCursor decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor.trim()), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|");
            if (parts.length != 2) {
                throw new IllegalArgumentException("Malformed cursor");
            }
            return new DecodedCursor(Instant.ofEpochMilli(Long.parseLong(parts[0])), UUID.fromString(parts[1]));
        } catch (IllegalArgumentException e) {
            throw new BusinessException(CommonErrorCode.VALIDATION, Messages.get("comment.error.invalid_cursor"));
        }
    }

    private static String encodeCursor(Instant createdAt, UUID id) {
        String raw = createdAt.toEpochMilli() + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private static String initials(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(INITIALS_SINGLE_WORD_LENGTH, parts[0].length()))
                .toUpperCase(Locale.ROOT);
        }
        return (parts[0].substring(0, 1) + parts[1].substring(0, 1)).toUpperCase(Locale.ROOT);
    }
}
