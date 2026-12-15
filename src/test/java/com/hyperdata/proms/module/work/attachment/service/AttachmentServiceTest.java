package com.hyperdata.proms.module.work.attachment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.storage.StorageDownloadUrl;
import com.hyperdata.proms.common.storage.StorageProperties;
import com.hyperdata.proms.common.storage.StorageService;
import com.hyperdata.proms.module.identity.client.contract.UserClient;
import com.hyperdata.proms.module.identity.client.dto.UserSummaryDto;
import com.hyperdata.proms.module.work.attachment.constant.AttachmentErrorCode;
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
import com.hyperdata.proms.module.work.task.constant.TaskErrorCode;
import com.hyperdata.proms.module.work.task.entity.Task;
import com.hyperdata.proms.module.work.task.repository.TaskActivityRepository;
import com.hyperdata.proms.module.work.task.repository.TaskRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class AttachmentServiceTest {

    @Mock
    private TaskAttachmentRepository attachmentRepository;
    @Mock
    private TaskRepository taskRepository;
    @Mock
    private TaskActivityRepository taskActivityRepository;
    @Mock
    private BoardClient boardClient;
    @Mock
    private UserClient userClient;
    @Mock
    private StorageService storageService;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private final StorageProperties storageProperties = new StorageProperties();
    private final AttachmentMapper attachmentMapper = Mappers.getMapper(AttachmentMapper.class);
    private AttachmentService attachmentService;

    private UUID tenantId;
    private UUID userId;
    private CurrentUser currentUser;

    @BeforeEach
    void setUp() {
        attachmentService = new AttachmentService(
            attachmentRepository,
            taskRepository,
            taskActivityRepository,
            boardClient,
            userClient,
            storageService,
            storageProperties,
            attachmentMapper,
            eventPublisher);
        tenantId = UUID.randomUUID();
        userId = UUID.randomUUID();
        currentUser = new CurrentUser(userId, "user@proms.co.id", tenantId, "member", 1L);
    }

    @Test
    @DisplayName("GIVEN guest on shared task WHEN uploadAttachment THEN throws FORBIDDEN_ATTACHMENT_UPLOAD")
    void givenGuest_whenUploadAttachment_thenThrowsForbidden() {
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("file", "a.pdf", "application/pdf", new byte[]{1, 2, 3});

        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(activeTask(taskId, boardId, true)));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.GUEST, false, BoardStatus.ACTIVE)));

        assertThatThrownBy(() -> attachmentService.uploadAttachment(taskId, currentUser, file))
            .isInstanceOf(BusinessException.class)
            .satisfies(ex -> assertThat(((BusinessException) ex).getCode())
                .isEqualTo(AttachmentErrorCode.FORBIDDEN_ATTACHMENT_UPLOAD));
    }

    @Test
    @DisplayName("GIVEN blocked .exe extension WHEN uploadAttachment THEN throws BR-TS-05")
    void givenBlockedExtension_whenUploadAttachment_thenThrowsBrTs05() {
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile(
            "file", "malware.exe", "application/octet-stream", new byte[]{1, 2, 3});

        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(activeTask(taskId, boardId, false)));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.MEMBER, false, BoardStatus.ACTIVE)));

        assertThatThrownBy(() -> attachmentService.uploadAttachment(taskId, currentUser, file))
            .isInstanceOf(BusinessException.class)
            .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(AttachmentErrorCode.BR_TS_05));
    }

    @Test
    @DisplayName("GIVEN valid PDF WHEN uploadAttachment THEN stores file, saves entity, and logs activity")
    void givenValidPdf_whenUploadAttachment_thenPersistsAndReturnsItem() {
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        UUID attId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("file", "diagram.pdf", "application/pdf", new byte[]{1, 2, 3});

        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(activeTask(taskId, boardId, false)));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.MEMBER, false, BoardStatus.ACTIVE)));
        given(
            storageService.store(eq(tenantId), eq("tasks"), eq("diagram.pdf"), eq("application/pdf"), any(), anyLong()))
            .willReturn(tenantId + "/tasks/2026/12/file.pdf");
        given(attachmentRepository.save(any(TaskAttachment.class))).willAnswer(inv -> {
            TaskAttachment a = inv.getArgument(0);
            a.setId(attId);
            a.setCreatedAt(Instant.now());
            return a;
        });
        given(storageService.generateDownloadUrl(any(), eq("diagram.pdf"), eq("application/pdf"), any(Duration.class)))
            .willReturn(new StorageDownloadUrl("/api/v1/attachments/content?sig=abc", Instant.now().plusSeconds(300)));
        given(userClient.findSummariesByIds(Set.of(userId)))
            .willReturn(List.of(new UserSummaryDto(userId, "Rina A", "rina@proms.co.id", null)));

        AttachmentItemResponse res = attachmentService.uploadAttachment(taskId, currentUser, file);

        assertThat(res.id()).isEqualTo(attId);
        assertThat(res.downloadUrl()).contains("sig=abc");
        verify(taskActivityRepository).save(any());
    }

    @Test
    @DisplayName("GIVEN guest on shared task WHEN getDownloadUrl THEN returns signed URL")
    void givenGuestOnSharedTask_whenGetDownloadUrl_thenReturnsSignedUrl() {
        UUID attId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        TaskAttachment att = activeAttachment(attId, taskId, UUID.randomUUID());

        given(attachmentRepository.findActiveTaskAttachmentById(attId)).willReturn(Optional.of(att));
        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(activeTask(taskId, boardId, true)));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.GUEST, false, BoardStatus.ACTIVE)));
        given(storageService.generateDownloadUrl(any(), eq("diagram.pdf"), eq("application/pdf"), any(Duration.class)))
            .willReturn(new StorageDownloadUrl("/api/v1/attachments/content?sig=abc", Instant.now().plusSeconds(300)));

        AttachmentDownloadResponse res = attachmentService.getDownloadUrl(attId, currentUser);

        assertThat(res.url()).contains("sig=abc");
    }

    @Test
    @DisplayName("GIVEN non-uploader normal member WHEN deleteAttachment THEN throws FORBIDDEN_TASK_EDIT")
    void givenNonUploaderMember_whenDeleteAttachment_thenThrowsForbidden() {
        UUID attId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        TaskAttachment att = activeAttachment(attId, taskId, UUID.randomUUID());

        given(attachmentRepository.findActiveTaskAttachmentById(attId)).willReturn(Optional.of(att));
        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(activeTask(taskId, boardId, false)));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.MEMBER, false, BoardStatus.ACTIVE)));

        assertThatThrownBy(() -> attachmentService.deleteAttachment(attId, currentUser, null))
            .isInstanceOf(BusinessException.class)
            .satisfies(ex -> assertThat(((BusinessException) ex).getCode())
                .isEqualTo(TaskErrorCode.FORBIDDEN_TASK_EDIT));
    }

    @Test
    @DisplayName("GIVEN uploader WHEN deleteAttachment THEN soft-deletes, logs activity, and publishes event")
    void givenUploader_whenDeleteAttachment_thenSoftDeletesAndPublishesEvent() {
        UUID attId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        TaskAttachment att = activeAttachment(attId, taskId, userId);

        given(attachmentRepository.findActiveTaskAttachmentById(attId)).willReturn(Optional.of(att));
        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(activeTask(taskId, boardId, false)));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.MEMBER, false, BoardStatus.ACTIVE)));

        attachmentService.deleteAttachment(attId, currentUser, null);

        assertThat(att.getDeletedAt()).isNotNull();
        assertThat(att.getDeletedBy()).isEqualTo(userId);
        verify(taskActivityRepository).save(any());
        verify(eventPublisher).publishEvent(new AttachmentDeletedEvent(att.getStorageKey()));
    }

    private Task activeTask(UUID taskId, UUID boardId, boolean shared) {
        Task task = new Task();
        task.setId(taskId);
        task.setTenantId(tenantId);
        task.setBoardId(boardId);
        task.setSharedWithClient(shared);
        return task;
    }

    private TaskAttachment activeAttachment(UUID attId, UUID taskId, UUID uploadedBy) {
        TaskAttachment att = new TaskAttachment();
        att.setId(attId);
        att.setTenantId(tenantId);
        att.setTaskId(taskId);
        att.setFileName("diagram.pdf");
        att.setMimeType("application/pdf");
        att.setSizeBytes(1234L);
        att.setStorageKey(tenantId + "/tasks/2026/12/file.pdf");
        att.setUploadedBy(uploadedBy);
        att.setCreatedAt(Instant.now());
        return att;
    }
}
