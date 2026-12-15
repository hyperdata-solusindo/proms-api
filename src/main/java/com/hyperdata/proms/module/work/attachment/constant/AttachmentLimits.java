package com.hyperdata.proms.module.work.attachment.constant;

import java.util.Set;

public final class AttachmentLimits {

    public static final long MAX_SIZE_BYTES = 26_214_400L;
    public static final long DOWNLOAD_TTL_SECONDS = 300L;
    public static final Set<String> BLOCKED_EXTENSIONS = Set.of(
        ".exe", ".bat", ".cmd", ".sh", ".ps1", ".msi", ".dll", ".vbs", ".js", ".jar", ".php", ".scr", ".com", ".pif");

    private AttachmentLimits() {
    }
}
