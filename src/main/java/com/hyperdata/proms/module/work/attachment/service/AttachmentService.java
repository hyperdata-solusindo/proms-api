package com.hyperdata.proms.module.work.attachment.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.exception.CommonErrorCode;
import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.TenantScoped;
import com.hyperdata.proms.common.storage.StorageDownloadUrl;
import com.hyperdata.proms.common.storage.StorageProperties;
import com.hyperdata.proms.common.storage.StorageService;
import com.hyperdata.proms.common.util.ConcurrencyGuard;
import com.hyperdata.proms.common.util.Lookups;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.identity.client.contract.UserClient;
import com.hyperdata.proms.module.identity.client.dto.UserSummaryDto;
import com.hyperdata.proms.module.work.attachment.constant.AttachmentErrorCode;
import com.hyperdata.proms.module.work.attachment.constant.AttachmentLimits;
import com.hyperdata.proms.module.work.attachment.dto.AttachmentDownloadResponse;
import com.hyperdata.proms.module.work.attachment.dto.AttachmentItemResponse;
import com.hyperdata.proms.module.work.attachment.entity.TaskAttachment;
import com.hyperdata.proms.module.work.attachment.event.AttachmentDeletedEvent;
import com.hyperdata.proms.module.work.attachment.mapper.AttachmentMapper;
import com.hyperdata.proms.module.work.attachment.repository.TaskAttachmentRepository;
import com.hyperdata.proms.module.work.board.constant.BoardMemberRole;
import com.hyperdata.proms.module.work.board.constant.BoardStatus;
import com.hyperdata.proms.module.work.client.contract.BoardClient;
import com.hyperdata.proms.module.work.client.dto.BoardPermissionDto;
import com.hyperdata.proms.module.work.client.dto.TaskUserDto;
import com.hyperdata.proms.module.work.task.constant.TaskActivityAction;
import com.hyperdata.proms.module.work.task.constant.TaskActivityField;
import com.hyperdata.proms.module.work.task.constant.TaskErrorCode;
import com.hyperdata.proms.module.work.task.entity.Task;
import com.hyperdata.proms.module.work.task.entity.TaskActivities;
import com.hyperdata.proms.module.work.task.repository.TaskActivityRepository;
import com.hyperdata.proms.module.work.task.repository.TaskRepository;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@TenantScoped
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AttachmentService {

    private static final String SCOPE_TASKS = "tasks";
    private static final String ACTIVITY_VALUE_KEY = "value";
    private static final int INITIALS_SINGLE_WORD_LENGTH = 2;
    private static final Set<String> READ_ONLY_ROLES = Set.of(BoardMemberRole.VIEWER, BoardMemberRole.GUEST);
    private static final Set<String> DELETE_PRIVILEGED_ROLES = Set.of(
        BoardMemberRole.OWNER, BoardMemberRole.ADMIN, BoardMemberRole.PM);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final TaskAttachmentRepository attachmentRepository;
    private final TaskRepository taskRepository;
    private final TaskActivityRepository taskActivityRepository;
    private final BoardClient boardClient;
    private final UserClient userClient;
    private final StorageService storageService;
    private final StorageProperties storageProperties;
    private final AttachmentMapper attachmentMapper;
    private final ApplicationEventPublisher eventPublisher;

    public List<AttachmentItemResponse> listAttachments(UUID taskId, CurrentUser currentUser) {
        Task task = findActiveTaskOrThrowTaskNotFound(taskId);
        resolveTaskReadPermission(task, currentUser.userId(), CommonErrorCode.TASK_NOT_FOUND, "task.error.not_found");

        List<TaskAttachment> attachments = attachmentRepository.findActiveByTaskId(taskId);
        if (attachments.isEmpty()) {
            return List.of();
        }
        Map<UUID, TaskUserDto> users = loadUsers(Lookups.extractIds(attachments, TaskAttachment::getUploadedBy));
        Duration ttl = downloadTtl();

        return attachments.stream().map(att -> {
            StorageDownloadUrl signed = storageService.generateDownloadUrl(
                att.getStorageKey(), att.getFileName(), att.getMimeType(), ttl);
            return attachmentMapper.toItemResponse(att, signed.url(), users.get(att.getUploadedBy()));
        }).toList();
    }

    @Transactional
    public AttachmentItemResponse uploadAttachment(UUID taskId, CurrentUser currentUser, MultipartFile file) {
        UUID userId = currentUser.userId();
        UUID tenantId = currentUser.activeTenantId();
        Task task = findActiveTaskOrThrowTaskNotFound(taskId);
        BoardPermissionDto permission = resolveTaskReadPermission(
            task, userId, CommonErrorCode.TASK_NOT_FOUND, "task.error.not_found");

        if (BoardStatus.ARCHIVED.equalsIgnoreCase(permission.boardStatus())) {
            throw new BusinessException(
                CommonErrorCode.BOARD_ARCHIVED,
                Messages.get("task.error.board_archived"),
                HttpStatus.CONFLICT);
        }
        if (!permission.isOwner() && READ_ONLY_ROLES.contains(permission.role())) {
            throw new BusinessException(
                AttachmentErrorCode.FORBIDDEN_ATTACHMENT_UPLOAD,
                Messages.get("attachment.error.forbidden_upload"),
                HttpStatus.FORBIDDEN);
        }

        ValidatedFile validated = validateFile(file);
        String storageKey;
        try (InputStream stream = file.getInputStream()) {
            storageKey = storageService.store(
                tenantId, SCOPE_TASKS, validated.fileName(), validated.mimeType(), stream, validated.sizeBytes());
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read uploaded attachment", ex);
        }

        try {
            TaskAttachment entity = new TaskAttachment();
            entity.setTenantId(tenantId);
            entity.setTaskId(taskId);
            entity.setFileName(validated.fileName());
            entity.setMimeType(validated.mimeType());
            entity.setSizeBytes(validated.sizeBytes());
            entity.setStorageKey(storageKey);
            entity.setUploadedBy(userId);

            TaskAttachment saved = attachmentRepository.save(entity);
            recordAttachmentActivity(task, userId, TaskActivityAction.ATTACHMENT_ADDED, null, validated.fileName());

            StorageDownloadUrl signed = storageService.generateDownloadUrl(
                saved.getStorageKey(), saved.getFileName(), saved.getMimeType(), downloadTtl());
            Map<UUID, TaskUserDto> users = loadUsers(Set.of(userId));
            return attachmentMapper.toItemResponse(saved, signed.url(), users.get(userId));
        } catch (RuntimeException ex) {
            storageService.delete(storageKey);
            throw ex;
        }
    }

    public AttachmentDownloadResponse getDownloadUrl(UUID attachmentId, CurrentUser currentUser) {
        TaskAttachment attachment = findAccessibleAttachment(attachmentId, currentUser.userId()).attachment();
        StorageDownloadUrl signed = storageService.generateDownloadUrl(
            attachment.getStorageKey(), attachment.getFileName(), attachment.getMimeType(), downloadTtl());
        return new AttachmentDownloadResponse(signed.url(), signed.expiresAt());
    }

    @Transactional
    public void deleteAttachment(UUID attachmentId, CurrentUser currentUser, String ifMatch) {
        UUID userId = currentUser.userId();
        AccessibleAttachment accessible = findAccessibleAttachment(attachmentId, userId);
        TaskAttachment attachment = accessible.attachment();
        BoardPermissionDto permission = accessible.permission();

        if (ifMatch != null && !ifMatch.isBlank()) {
            ConcurrencyGuard.requireMatch(ifMatch, attachment.getCreatedAt(), null);
        }

        if (BoardStatus.ARCHIVED.equalsIgnoreCase(permission.boardStatus())) {
            throw new BusinessException(
                CommonErrorCode.BOARD_ARCHIVED,
                Messages.get("task.error.board_archived"),
                HttpStatus.CONFLICT);
        }

        boolean canDelete = attachment.getUploadedBy().equals(userId)
            || permission.isOwner()
            || DELETE_PRIVILEGED_ROLES.contains(permission.role());
        if (!canDelete) {
            throw new BusinessException(
                TaskErrorCode.FORBIDDEN_TASK_EDIT,
                Messages.get("attachment.error.forbidden_delete"),
                HttpStatus.FORBIDDEN);
        }

        attachment.setDeletedAt(Instant.now());
        attachment.setDeletedBy(userId);
        attachmentRepository.save(attachment);

        recordAttachmentActivity(
            accessible.task(), userId, TaskActivityAction.ATTACHMENT_REMOVED, attachment.getFileName(), null);
        eventPublisher.publishEvent(new AttachmentDeletedEvent(attachment.getStorageKey()));
    }

    public InputStream openSignedContent(
        String storageKey,
        String fileName,
        String mimeType,
        long expiresEpoch,
        String signature) {
        return storageService.openStream(storageKey, fileName, mimeType, expiresEpoch, signature);
    }

    private record AccessibleAttachment(TaskAttachment attachment, Task task, BoardPermissionDto permission) {
    }

    private AccessibleAttachment findAccessibleAttachment(UUID attachmentId, UUID userId) {
        TaskAttachment attachment = attachmentRepository.findActiveTaskAttachmentById(attachmentId)
            .orElseThrow(() -> new ResourceNotFoundException(
                AttachmentErrorCode.ATTACHMENT_NOT_FOUND,
                Messages.get("attachment.error.not_found")));

        Task task = taskRepository.findActiveById(attachment.getTaskId())
            .orElseThrow(() -> new ResourceNotFoundException(
                AttachmentErrorCode.ATTACHMENT_NOT_FOUND,
                Messages.get("attachment.error.not_found")));

        BoardPermissionDto permission = resolveTaskReadPermission(
            task, userId, AttachmentErrorCode.ATTACHMENT_NOT_FOUND, "attachment.error.not_found");
        return new AccessibleAttachment(attachment, task, permission);
    }

    private Task findActiveTaskOrThrowTaskNotFound(UUID taskId) {
        return taskRepository.findActiveById(taskId)
            .orElseThrow(() -> new ResourceNotFoundException(
                CommonErrorCode.TASK_NOT_FOUND,
                Messages.get("task.error.not_found")));
    }

    private BoardPermissionDto resolveTaskReadPermission(
        Task task,
        UUID userId,
        String notFoundCode,
        String notFoundMsgKey) {
        BoardPermissionDto permission = boardClient.getPermission(task.getBoardId(), userId)
            .orElseThrow(() -> new ResourceNotFoundException(notFoundCode, Messages.get(notFoundMsgKey)));
        if (!permission.isOwner()
            && BoardMemberRole.GUEST.equalsIgnoreCase(permission.role())
            && !task.isSharedWithClient()) {
            throw new ResourceNotFoundException(notFoundCode, Messages.get(notFoundMsgKey));
        }
        return permission;
    }

    private record ValidatedFile(String fileName, String mimeType, long sizeBytes) {
    }

    private ValidatedFile validateFile(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new BusinessException(
                AttachmentErrorCode.BR_TS_05,
                Messages.get("attachment.error.invalid_file"));
        }
        long maxBytes = Math.min(storageProperties.getMaxSizeBytes(), AttachmentLimits.MAX_SIZE_BYTES);
        if (file.getSize() > maxBytes) {
            throw new BusinessException(
                AttachmentErrorCode.BR_TS_05,
                Messages.get("attachment.error.too_large"));
        }
        String fileName = sanitizeFilename(file.getOriginalFilename());
        String ext = extractExtension(fileName);
        if (AttachmentLimits.BLOCKED_EXTENSIONS.contains(ext)) {
            throw new BusinessException(
                AttachmentErrorCode.BR_TS_05,
                Messages.get("attachment.error.blocked_extension"));
        }
        String mimeType = normalizeMimeType(file.getContentType());
        if (mimeType == null || !storageProperties.getAllowedMimeTypes().contains(mimeType)) {
            throw new BusinessException(
                AttachmentErrorCode.BR_TS_05,
                Messages.get("attachment.error.mime_not_allowed", mimeType));
        }
        return new ValidatedFile(fileName, mimeType, file.getSize());
    }

    private void recordAttachmentActivity(
        Task task,
        UUID actorId,
        String action,
        String oldFileName,
        String newFileName) {
        TaskActivities activity = new TaskActivities();
        activity.setTenantId(task.getTenantId());
        activity.setTaskId(task.getId());
        activity.setActorId(actorId);
        activity.setAction(action);
        activity.setField(TaskActivityField.ATTACHMENT);
        activity.setOldValue(toActivityJson(oldFileName));
        activity.setNewValue(toActivityJson(newFileName));
        taskActivityRepository.save(activity);
    }

    private Duration downloadTtl() {
        long seconds = storageProperties.getDownloadTtlSeconds() > 0
            ? storageProperties.getDownloadTtlSeconds()
            : AttachmentLimits.DOWNLOAD_TTL_SECONDS;
        return Duration.ofSeconds(seconds);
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

    private static String toActivityJson(String value) {
        if (value == null) {
            return null;
        }
        try {
            return JSON.writeValueAsString(Collections.singletonMap(ACTIVITY_VALUE_KEY, value));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize attachment activity", e);
        }
    }

    private static String normalizeMimeType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return null;
        }
        int semi = contentType.indexOf(';');
        String base = semi >= 0 ? contentType.substring(0, semi) : contentType;
        return base.trim().toLowerCase(Locale.ROOT);
    }

    private static String sanitizeFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return "file";
        }
        String nameOnly = filename.replace("\\", "/");
        int lastSlash = nameOnly.lastIndexOf('/');
        if (lastSlash >= 0) {
            nameOnly = nameOnly.substring(lastSlash + 1);
        }
        return nameOnly.isBlank() ? "file" : nameOnly;
    }

    private static String extractExtension(String filename) {
        int dotIdx = filename.lastIndexOf('.');
        if (dotIdx < 0 || dotIdx == filename.length() - 1) {
            return "";
        }
        return filename.substring(dotIdx).toLowerCase(Locale.ROOT);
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
