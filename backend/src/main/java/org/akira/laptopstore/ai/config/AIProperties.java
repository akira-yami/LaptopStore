package org.akira.laptopstore.ai.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "app.ai")
@Getter
@Setter
public class AIProperties {
    private boolean enabled = true;
    private String provider = "deepseek";
    private String apiKey;
    private String model = "deepseek-flash";
    private long timeoutMs = 10000;
}
