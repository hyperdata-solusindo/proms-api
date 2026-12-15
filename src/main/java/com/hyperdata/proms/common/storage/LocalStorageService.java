package com.hyperdata.proms.common.storage;

import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.exception.CommonErrorCode;
import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.storage.driver", havingValue = "local", matchIfMissing = true)
public class LocalStorageService implements StorageService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final int EPHEMERAL_KEY_BYTES = 32;

    private final StorageProperties properties;
    private volatile byte[] ephemeralSecret;

    @Override
    public String store(
        UUID tenantId,
        String scopeFolder,
        String originalFilename,
        String mimeType,
        InputStream content,
        long sizeBytes) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String ext = extractSafeExtension(originalFilename);
        String cleanScope = (scopeFolder == null || scopeFolder.isBlank())
            ? "files"
            : scopeFolder.replaceAll("[^a-zA-Z0-9_-]", "");
        String storageKey = String.format(
            "%s/%s/%04d/%02d/%s%s",
            tenantId, cleanScope, today.getYear(), today.getMonthValue(), UUID.randomUUID(), ext);

        Path target = resolveSafeTarget(storageKey, "Invalid storage path");
        try {
            Files.createDirectories(target.getParent());
            Files.copy(content, target, StandardCopyOption.REPLACE_EXISTING);
            log.debug("Stored file for tenantId={} scope={} sizeBytes={}", tenantId, cleanScope, sizeBytes);
            return storageKey;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store file", ex);
        }
    }

    @Override
    public StorageDownloadUrl generateDownloadUrl(String storageKey, String fileName, String mimeType, Duration ttl) {
        Instant expiresAt = Instant.now().plus(ttl);
        long expiresEpoch = expiresAt.getEpochSecond();
        String sig = sign(storageKey, fileName, mimeType, expiresEpoch);
        String baseUrl = properties.getPublicBaseUrl() != null ? properties.getPublicBaseUrl().trim() : "";
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        String url = baseUrl
            + "/api/v1/attachments/content?key=" + urlEncode(storageKey)
            + "&name=" + urlEncode(fileName)
            + "&mime=" + urlEncode(mimeType)
            + "&expires=" + expiresEpoch
            + "&sig=" + urlEncode(sig);
        return new StorageDownloadUrl(url, expiresAt);
    }

    @Override
    public InputStream openStream(
        String storageKey,
        String fileName,
        String mimeType,
        long expiresEpoch,
        String signature) {
        if (expiresEpoch < Instant.now().getEpochSecond() || signature == null || signature.isBlank()) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN, "Download link expired or invalid",
                HttpStatus.FORBIDDEN);
        }
        String expectedSig = sign(storageKey, fileName, mimeType, expiresEpoch);
        boolean valid = MessageDigest.isEqual(
            expectedSig.getBytes(StandardCharsets.UTF_8),
            signature.getBytes(StandardCharsets.UTF_8));
        if (!valid) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN, "Invalid download signature", HttpStatus.FORBIDDEN);
        }

        Path target = resolveSafeTarget(storageKey, "Invalid storage key");
        if (!Files.exists(target) || !Files.isRegularFile(target)) {
            throw new ResourceNotFoundException("Attachment", storageKey);
        }
        try {
            return Files.newInputStream(target);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to open stored file", ex);
        }
    }

    @Override
    public void delete(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            return;
        }
        Path target = resolveSafeTarget(storageKey, "Invalid storage key");
        try {
            Files.deleteIfExists(target);
        } catch (IOException ex) {
            log.warn("Failed to delete file for storageKey={}", storageKey, ex);
        }
    }

    private Path resolveSafeTarget(String storageKey, String errorMessage) {
        Path root = Path.of(properties.getLocalPath()).toAbsolutePath().normalize();
        Path target = root.resolve(storageKey).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalArgumentException(errorMessage);
        }
        return target;
    }

    private String sign(String storageKey, String fileName, String mimeType, long expiresEpoch) {
        String canonical = storageKey + "|" + fileName + "|" + mimeType + "|" + expiresEpoch;
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(resolveSecretBytes(), HMAC_ALGORITHM));
            byte[] raw = mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to sign download URL", ex);
        }
    }

    private byte[] resolveSecretBytes() {
        String configured = properties.getSigningSecret();
        if (configured != null && !configured.isBlank()) {
            return configured.getBytes(StandardCharsets.UTF_8);
        }
        byte[] current = this.ephemeralSecret;
        if (current == null) {
            synchronized (this) {
                if (this.ephemeralSecret == null) {
                    byte[] generated = new byte[EPHEMERAL_KEY_BYTES];
                    new SecureRandom().nextBytes(generated);
                    this.ephemeralSecret = generated;
                }
                current = this.ephemeralSecret;
            }
        }
        return current;
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    private String extractSafeExtension(String filename) {
        if (filename == null) {
            return "";
        }
        int dotIdx = filename.lastIndexOf('.');
        if (dotIdx < 0 || dotIdx == filename.length() - 1) {
            return "";
        }
        String rawExt = filename.substring(dotIdx).replaceAll("[^a-zA-Z0-9.]", "");
        return rawExt.length() > 10 ? "" : rawExt.toLowerCase();
    }
}
