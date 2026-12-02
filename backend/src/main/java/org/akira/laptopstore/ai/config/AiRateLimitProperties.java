package org.akira.laptopstore.ai.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Data;

@Data
@ConfigurationProperties(prefix = "app.ai.rate-limit")
public class AiRateLimitProperties {

    private boolean enabled = true;
    private int guestPerMinute = 10;
    private int userPerMinute = 30;

    /**
     * CIDR blocks / IPs of proxies (Cloudflare, Railway edge, local reverse proxy)
     * whose forwarding headers ({@code CF-Connecting-IP}, {@code X-Forwarded-For})
     * may be trusted when resolving the real client IP. Empty by default so that a
     * naked deployment never trusts spoofable headers; populate via
     * {@code AI_RATE_LIMIT_TRUSTED_PROXIES} in front of a real proxy.
     */
    private List<String> trustedProxies = List.of();
}
