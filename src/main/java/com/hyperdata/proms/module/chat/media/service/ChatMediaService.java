package com.hyperdata.proms.module.chat.media.service;

import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.exception.CommonErrorCode;
import com.hyperdata.proms.common.exception.UnauthenticatedException;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.SecurityContextHelper;
import com.hyperdata.proms.common.security.TenantContextHelper;
import com.hyperdata.proms.common.storage.StorageProperties;
import com.hyperdata.proms.common.storage.StorageService;
import com.hyperdata.proms.module.chat.media.constant.MediaConstants;
import com.hyperdata.proms.module.chat.media.dto.MediaUploadResponse;
import com.hyperdata.proms.module.chat.media.entity.Attachment;
import com.hyperdata.proms.module.chat.media.repository.AttachmentRepository;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatMediaService {

    private final StorageService storageService;
    private final StorageProperties storageProperties;
    private final AttachmentRepository attachmentRepository;

    @Transactional
    public MediaUploadResponse upload(MultipartFile file) {
        UUID tenantId = TenantContextHelper.requireActiveTenantId();
        UUID userId = SecurityContextHelper.getCurrentUser()
            .map(CurrentUser::userId)
            .orElseThrow(UnauthenticatedException::new);

        validateFile(file);

        String originalFilename = sanitizeFilename(file.getOriginalFilename());
        String mimeType = normalizeMimeType(file.getContentType());
        long sizeBytes = file.getSize();

        String storageKey;
        try (InputStream content = file.getInputStream()) {
            storageKey = storageService.store(tenantId, originalFilename, mimeType, content, sizeBytes);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read uploaded file", ex);
        }

        try {
            Attachment attachment = new Attachment();
            attachment.setTenantId(tenantId);
            attachment.setFileName(originalFilename);
            attachment.setMimeType(mimeType);
            attachment.setSizeBytes(sizeBytes);
            attachment.setStorageKey(storageKey);
            attachment.setUploadedBy(userId);

            Attachment saved = attachmentRepository.save(attachment);
            log.info(
                "Uploaded chat attachment id={} tenantId={} mimeType={} sizeBytes={}",
                saved.getId(),
                tenantId,
                mimeType,
                sizeBytes);

            return new MediaUploadResponse(
                saved.getId(),
                saved.getFileName(),
                saved.getMimeType(),
                saved.getSizeBytes(),
                saved.getStorageKey(),
                saved.getUploadedBy(),
                saved.getCreatedAt());
        } catch (RuntimeException ex) {
            storageService.delete(storageKey);
            throw ex;
        }
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new BusinessException(
                CommonErrorCode.BAD_REQUEST,
                Messages.get(MediaConstants.MSG_FILE_EMPTY),
                HttpStatus.BAD_REQUEST);
        }

        if (file.getSize() > storageProperties.getMaxSizeBytes()) {
            throw new BusinessException(
                MediaConstants.ERR_PAYLOAD_TOO_LARGE,
                Messages.get(MediaConstants.MSG_FILE_TOO_LARGE, storageProperties.getMaxSizeBytes()),
                HttpStatus.PAYLOAD_TOO_LARGE);
        }

        String mimeType = normalizeMimeType(file.getContentType());
        if (mimeType == null || !storageProperties.getAllowedMimeTypes().contains(mimeType)) {
            throw new BusinessException(
                CommonErrorCode.BAD_REQUEST,
                Messages.get(MediaConstants.MSG_FILE_MIME_NOT_ALLOWED, mimeType),
                HttpStatus.BAD_REQUEST);
        }
    }

    private String normalizeMimeType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return null;
        }
        int semi = contentType.indexOf(';');
        String base = semi >= 0 ? contentType.substring(0, semi) : contentType;
        return base.trim().toLowerCase(Locale.ROOT);
    }

    private String sanitizeFilename(String filename) {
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
}
