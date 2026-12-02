package org.akira.laptopstore.ai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Daily token-cost guardrails for model calls. Counters are in-memory and reset
 * at UTC midnight, matching the zero-dependency, self-written style of the rest
 * of the AI module (no new table, no external cache).
 */
@Data
@ConfigurationProperties(prefix = "app.ai.token-quota")
public class AiTokenQuotaProperties {

    private boolean enabled = true;

    /**
     * Max estimated tokens (input + output) a single authenticated user may spend
     * per UTC day. Guests share the global budget and the per-minute request
     * limiter rather than a per-identity daily token budget.
     */
    private long dailyPerUser = 50_000L;

    /**
     * Max estimated tokens the whole application may spend per UTC day across all
     * callers. Acts as a hard ceiling on model spend for the project scale.
     */
    private long dailyGlobal = 1_000_000L;
}
