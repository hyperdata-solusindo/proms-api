package com.hyperdata.proms.module.chat.media.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.storage.StorageProperties;
import com.hyperdata.proms.common.storage.StorageService;
import com.hyperdata.proms.module.chat.media.dto.MediaUploadResponse;
import com.hyperdata.proms.module.chat.media.entity.Attachment;
import com.hyperdata.proms.module.chat.media.repository.AttachmentRepository;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class ChatMediaServiceTest {

    @Mock
    private StorageService storageService;

    @Mock
    private AttachmentRepository attachmentRepository;

    private StorageProperties storageProperties;
    private ChatMediaService chatMediaService;
    private UUID tenantId;
    private UUID userId;

    @BeforeEach
    void setUp() {
        storageProperties = new StorageProperties();
        chatMediaService = new ChatMediaService(storageService, storageProperties, attachmentRepository);

        tenantId = UUID.randomUUID();
        userId = UUID.randomUUID();
        CurrentUser currentUser = new CurrentUser(userId, "user@proms.local", tenantId, "member", 1L);
        SecurityContextHolder.getContext()
            .setAuthentication(new UsernamePasswordAuthenticationToken(currentUser, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Given valid image file, When upload is called, Then stores file and returns attachment metadata")
    void uploadSuccess() {
        MockMultipartFile file = new MockMultipartFile(
            "file", "avatar.png", "image/png", "png-bytes".getBytes(StandardCharsets.UTF_8));
        String storageKey = tenantId + "/chat/2026/12/file.png";
        when(storageService.store(any(), anyString(), anyString(), any(), anyLong()))
            .thenReturn(storageKey);

        UUID attachmentId = UUID.randomUUID();
        when(attachmentRepository.save(any(Attachment.class))).thenAnswer(inv -> {
            Attachment saved = inv.getArgument(0);
            saved.setId(attachmentId);
            saved.setCreatedAt(Instant.now());
            return saved;
        });

        MediaUploadResponse response = chatMediaService.upload(file);

        assertThat(response.id()).isEqualTo(attachmentId);
        assertThat(response.fileName()).isEqualTo("avatar.png");
        assertThat(response.mimeType()).isEqualTo("image/png");
        assertThat(response.storageKey()).isEqualTo(storageKey);
        assertThat(response.uploadedBy()).isEqualTo(userId);
    }

    @Test
    @DisplayName("Given empty file, When upload is called, Then throws BusinessException with 400")
    void uploadEmptyFileThrowsBadRequest() {
        MockMultipartFile file = new MockMultipartFile("file", "empty.png", "image/png", new byte[0]);

        assertThatThrownBy(() -> chatMediaService.upload(file))
            .isInstanceOf(BusinessException.class)
            .satisfies(ex -> assertThat(((BusinessException) ex).getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    @DisplayName("Given disallowed MIME type, When upload is called, Then throws BusinessException with 400")
    void uploadDisallowedMimeThrowsBadRequest() {
        MockMultipartFile file = new MockMultipartFile(
            "file", "script.sh", "application/x-sh", "echo hi".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> chatMediaService.upload(file))
            .isInstanceOf(BusinessException.class)
            .satisfies(ex -> assertThat(((BusinessException) ex).getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    @DisplayName("Given file exceeding max size, When upload is called, Then throws BusinessException with 413")
    void uploadOversizedFileThrowsPayloadTooLarge() {
        storageProperties.setMaxSizeBytes(4L);
        MockMultipartFile file = new MockMultipartFile(
            "file", "big.png", "image/png", "12345".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> chatMediaService.upload(file))
            .isInstanceOf(BusinessException.class)
            .satisfies(
                ex -> assertThat(((BusinessException) ex).getHttpStatus()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE));
    }

    @Test
    @DisplayName("Given DB save fails after file stored, When upload is called, Then deletes stored file")
    void uploadDeletesStoredFileOnDbFailure() {
        MockMultipartFile file = new MockMultipartFile(
            "file", "avatar.png", "image/png", "png-bytes".getBytes(StandardCharsets.UTF_8));
        String storageKey = tenantId + "/chat/2026/12/file.png";
        when(storageService.store(any(), anyString(), anyString(), any(), anyLong()))
            .thenReturn(storageKey);
        when(attachmentRepository.save(any(Attachment.class))).thenThrow(new RuntimeException("DB error"));

        assertThatThrownBy(() -> chatMediaService.upload(file)).isInstanceOf(RuntimeException.class);
        verify(storageService).delete(storageKey);
    }
}
