package com.hyperdata.proms.module.work.attachment.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyperdata.proms.common.exception.GlobalExceptionHandler;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.work.attachment.dto.AttachmentDownloadResponse;
import com.hyperdata.proms.module.work.attachment.dto.AttachmentItemResponse;
import com.hyperdata.proms.module.work.attachment.service.AttachmentService;
import com.hyperdata.proms.module.work.client.dto.TaskUserDto;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class AttachmentControllerTest {

    @Mock
    private AttachmentService attachmentService;

    @InjectMocks
    private AttachmentController controller;

    private MockMvc mockMvc;
    private CurrentUser currentUser;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
        currentUser = new CurrentUser(UUID.randomUUID(), "user@proms.co.id", UUID.randomUUID(), "member", 1L);
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(currentUser, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GIVEN authenticated user WHEN GET /api/v1/tasks/{taskId}/attachments THEN returns 200")
    void givenAuthenticatedUser_whenListAttachments_thenReturns200() throws Exception {
        UUID taskId = UUID.randomUUID();
        AttachmentItemResponse item = new AttachmentItemResponse(
            UUID.randomUUID(), "panel.jpg", "image/jpeg", 482113L, "/api/v1/attachments/content?sig=x",
            new TaskUserDto(currentUser.userId(), "Rina A", "RA", null), Instant.now());

        given(attachmentService.listAttachments(taskId, currentUser)).willReturn(List.of(item));

        mockMvc.perform(get("/api/v1/tasks/{taskId}/attachments", taskId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200))
            .andExpect(jsonPath("$.data[0].fileName").value("panel.jpg"));
    }

    @Test
    @DisplayName("GIVEN multipart file WHEN POST /api/v1/tasks/{taskId}/attachments THEN returns 201")
    void givenMultipartFile_whenUploadAttachment_thenReturns201() throws Exception {
        UUID taskId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("file", "panel.jpg", "image/jpeg", new byte[]{1, 2, 3});
        AttachmentItemResponse item = new AttachmentItemResponse(
            UUID.randomUUID(), "panel.jpg", "image/jpeg", 3L, "/api/v1/attachments/content?sig=x",
            new TaskUserDto(currentUser.userId(), "Rina A", "RA", null), Instant.now());

        given(attachmentService.uploadAttachment(eq(taskId), eq(currentUser), any())).willReturn(item);

        mockMvc.perform(multipart("/api/v1/tasks/{taskId}/attachments", taskId)
            .file(file)
            .header("Idempotency-Key", "7f3c2a1e-mob-0002"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.statusCode").value(201))
            .andExpect(jsonPath("$.data.fileName").value("panel.jpg"));
    }

    @Test
    @DisplayName("GIVEN attachmentId WHEN GET /api/v1/attachments/{id}/download THEN returns 200")
    void givenAttachmentId_whenGetDownloadUrl_thenReturns200() throws Exception {
        UUID attId = UUID.randomUUID();
        given(attachmentService.getDownloadUrl(attId, currentUser))
            .willReturn(
                new AttachmentDownloadResponse("/api/v1/attachments/content?sig=x", Instant.now().plusSeconds(300)));

        mockMvc.perform(get("/api/v1/attachments/{attachmentId}/download", attId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.url").value("/api/v1/attachments/content?sig=x"));
    }

    @Test
    @DisplayName("GIVEN attachmentId WHEN DELETE /api/v1/attachments/{id} THEN returns 200")
    void givenAttachmentId_whenDeleteAttachment_thenReturns200() throws Exception {
        UUID attId = UUID.randomUUID();

        mockMvc.perform(delete("/api/v1/attachments/{attachmentId}", attId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200));
    }

    @Test
    @DisplayName("GIVEN signed params WHEN GET /api/v1/attachments/content THEN streams bytes with security headers")
    void givenSignedParams_whenDownloadContent_thenStreamsWithSecurityHeaders() throws Exception {
        given(attachmentService.openSignedContent("k", "panel.jpg", "image/jpeg", 9999999999L, "sig"))
            .willReturn(new ByteArrayInputStream("ok".getBytes(StandardCharsets.UTF_8)));

        mockMvc.perform(get("/api/v1/attachments/content")
            .param("key", "k")
            .param("name", "panel.jpg")
            .param("mime", "image/jpeg")
            .param("expires", "9999999999")
            .param("sig", "sig"))
            .andExpect(status().isOk())
            .andExpect(header().string("X-Content-Type-Options", "nosniff"))
            .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"panel.jpg\""));
    }
}
