package com.hyperdata.proms.common.storage;

import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.storage")
public class StorageProperties {

    private String driver = "local";
    private String localPath = "./uploads";
    private String publicBaseUrl = "";
    private String signingSecret = "";
    private long downloadTtlSeconds = 300L;
    private long maxSizeBytes = 26_214_400L;
    private List<String> allowedMimeTypes = List.of(
        "image/jpeg",
        "image/png",
        "image/webp",
        "image/gif",
        "application/pdf",
        "application/msword",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.ms-excel",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "text/plain");
}
