package org.akira.laptopstore.ai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.ai.rate-limit")
public class AiRateLimitProperties {

    private boolean enabled = true;
    private int guestPerMinute = 10;
    private int userPerMinute = 30;
}
