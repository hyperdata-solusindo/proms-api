package com.hyperdata.proms.common.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.broadcasting")
public class BroadcastingProperties {

    private String key = "proms-local-key";
    private String secret = "proms-local-secret";
}
