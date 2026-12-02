package org.akira.laptopstore.ai.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import org.akira.laptopstore.ai.config.AiTokenQuotaProperties;
import org.akira.laptopstore.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * In-memory daily token-cost quota for model calls. Tracks estimated token
 * spend
 * per authenticated user and across the whole app, resetting at UTC midnight.
 *
 * <p>
 * Zero-dependency and self-written, consistent with the rest of the AI module;
 * no DB table and no external cache. Counters are per-instance, so on a
 * horizontally
 * scaled deployment the effective ceiling multiplies by the instance count —
 * the
 * per-minute request limiter and the edge (Cloudflare) rules remain the outer
 * guard.
 *
 * <p>
 * Exceeding a quota throws a {@link BusinessException} with code
 * {@code AI_QUOTA_EXCEEDED} (distinct from {@code RATE_LIMITED}) so the
 * standard
 * handler renders a 429 with a Vietnamese message.
 */
@Service
public class AiTokenQuotaService {

    public static final String QUOTA_EXCEEDED_CODE = "AI_QUOTA_EXCEEDED";
    private static final String QUOTA_EXCEEDED_MESSAGE = "Bạn đã dùng hết lượng tư vấn AI trong ngày hôm nay. Vui lòng quay lại vào ngày mai nhé.";
    private static final String GLOBAL_QUOTA_EXCEEDED_MESSAGE = "Trợ lý AI đang tạm quá tải trong hôm nay. Bạn vui lòng thử lại sau hoặc dùng SmartFit nhé.";

    private static final Logger log = LoggerFactory.getLogger(AiTokenQuotaService.class);
    /**
     * Rough heuristic when the model does not report usage: ~4 characters per
     * token.
     */
    private static final int CHARS_PER_TOKEN = 4;

    private final AiTokenQuotaProperties properties;
    private final Clock clock;

    private final ConcurrentHashMap<Long, AtomicLong> perUserTokens = new ConcurrentHashMap<>();
    private final AtomicLong globalTokens = new AtomicLong();
    private volatile LocalDate currentDay;

    @Autowired
    public AiTokenQuotaService(AiTokenQuotaProperties properties) {
        this(properties, Clock.systemUTC());
    }

    AiTokenQuotaService(AiTokenQuotaProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        this.currentDay = today();
    }

    /**
     * Rejects the call up front when the caller (or the whole app) has already
     * exhausted today's token budget. Called before the model request so an
     * exhausted caller never triggers another paid call.
     */
    public void checkQuota(Long userId) {
        if (!properties.isEnabled()) {
            return;
        }
        rollOverIfNewDay();

        if (globalTokens.get() >= properties.getDailyGlobal()) {
            log.warn("AI daily global token quota reached: used={}, cap={}",
                    globalTokens.get(), properties.getDailyGlobal());
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, QUOTA_EXCEEDED_CODE,
                    GLOBAL_QUOTA_EXCEEDED_MESSAGE);
        }
        if (userId != null && userId > 0) {
            long used = perUserTokens.getOrDefault(userId, new AtomicLong()).get();
            if (used >= properties.getDailyPerUser()) {
                log.warn("AI daily per-user token quota reached: userId={}, used={}, cap={}",
                        userId, used, properties.getDailyPerUser());
                throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, QUOTA_EXCEEDED_CODE,
                        QUOTA_EXCEEDED_MESSAGE);
            }
        }
    }

    /**
     * Records the estimated token spend of a completed model call against the
     * caller's and the global daily budget.
     */
    public void recordUsage(Long userId, long tokens) {
        if (!properties.isEnabled() || tokens <= 0) {
            return;
        }
        rollOverIfNewDay();
        globalTokens.addAndGet(tokens);
        if (userId != null && userId > 0) {
            perUserTokens.computeIfAbsent(userId, k -> new AtomicLong()).addAndGet(tokens);
        }
    }

    /**
     * Estimates tokens from character counts when the model does not report real
     * usage. Uses the common ~4 chars/token heuristic over input + output.
     */
    public long estimateTokens(String input, String output) {
        int chars = (input == null ? 0 : input.length()) + (output == null ? 0 : output.length());
        return Math.max(1L, (long) Math.ceil((double) chars / CHARS_PER_TOKEN));
    }

    private void rollOverIfNewDay() {
        LocalDate today = today();
        if (!today.equals(currentDay)) {
            synchronized (this) {
                if (!today.equals(currentDay)) {
                    perUserTokens.clear();
                    globalTokens.set(0L);
                    currentDay = today;
                }
            }
        }
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(ZoneOffset.UTC));
    }
}
