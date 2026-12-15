package com.hyperdata.proms.module.work.attachment.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.SecurityContextHelper;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.work.attachment.dto.AttachmentDownloadResponse;
import com.hyperdata.proms.module.work.attachment.dto.AttachmentItemResponse;
import com.hyperdata.proms.module.work.attachment.service.AttachmentService;
import java.io.InputStream;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
public class AttachmentController implements AttachmentApi {

    private final AttachmentService attachmentService;

    @Override
    public RestResponse<List<AttachmentItemResponse>> listAttachments(UUID taskId) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.ok(
            attachmentService.listAttachments(taskId, currentUser),
            Messages.get("attachment.list.retrieved"));
    }

    @Override
    public RestResponse<AttachmentItemResponse> uploadAttachment(
        UUID taskId,
        String idempotencyKey,
        MultipartFile file) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.created(
            attachmentService.uploadAttachment(taskId, currentUser, file),
            Messages.get("attachment.uploaded.success"));
    }

    @Override
    public RestResponse<AttachmentDownloadResponse> getDownloadUrl(UUID attachmentId) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.ok(
            attachmentService.getDownloadUrl(attachmentId, currentUser),
            Messages.get("attachment.download.retrieved"));
    }

    @Override
    public RestResponse<Void> deleteAttachment(UUID attachmentId, String ifMatch) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        attachmentService.deleteAttachment(attachmentId, currentUser, ifMatch);
        return RestResponse.ok(null, Messages.get("attachment.deleted.success"));
    }

    @Override
    public ResponseEntity<InputStreamResource> streamSignedContent(
        String key,
        String name,
        String mime,
        long expires,
        String sig) {
        InputStream stream = attachmentService.openSignedContent(key, name, mime, expires, sig);
        String safeName = (name == null || name.isBlank()) ? "attachment" : name.replace("\"", "");
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(mime);
        } catch (IllegalArgumentException ex) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
            .contentType(mediaType)
            .cacheControl(CacheControl.noStore().mustRevalidate())
            .header("X-Content-Type-Options", "nosniff")
            .header(
                HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(safeName).build().toString())
            .body(new InputStreamResource(stream));
    }
}
