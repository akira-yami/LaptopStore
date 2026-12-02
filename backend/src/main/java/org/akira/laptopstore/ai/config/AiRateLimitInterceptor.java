package org.akira.laptopstore.ai.config;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.security.principal.CustomUserDetails;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Zero-dependency in-memory fixed-window rate limiter for the public AI/chatbot
 * endpoints. Exceeding the per-caller limit throws a {@link BusinessException}
 * with code {@code RATE_LIMITED} so {@code GlobalExceptionHandler} renders the
 * standard 429 error body.
 *
 * <p>
 * Keying is multi-dimensional to make abuse harder:
 * <ul>
 * <li>Authenticated callers are limited by <b>both</b> user id and real client
 * IP; tripping either dimension returns 429. This stops one account from
 * fanning out across many IPs and one IP from driving many accounts.</li>
 * <li>Guests are limited by their real client IP (resolved through trusted
 * proxies), not the session id, so dropping the {@code JSESSIONID} cookie
 * no longer resets the counter.</li>
 * </ul>
 *
 * <p>
 * The window map is bounded: stale windows are evicted lazily so the key
 * space (IP / user) cannot grow without bound, mirroring the eviction policy of
 * {@code BoundedChatMemoryRepository}.
 */
public class AiRateLimitInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(AiRateLimitInterceptor.class);

    private static final long WINDOW_SECONDS = 60L;
    /** Soft cap on tracked windows; above this, expired entries are swept. */
    private static final int MAX_TRACKED_WINDOWS = 50_000;

    private final AiRateLimitProperties properties;
    private final ClientIpResolver clientIpResolver;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public AiRateLimitInterceptor(AiRateLimitProperties properties) {
        this.properties = properties;
        this.clientIpResolver = new ClientIpResolver(properties.getTrustedProxies());
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!properties.isEnabled()) {
            return true;
        }

        String clientIp = clientIpResolver.resolve(request);
        CustomUserDetails user = currentUser();

        // Each dimension is checked independently; exceeding any one trips 429.
        List<Dimension> dimensions = new ArrayList<>(2);
        if (user != null) {
            dimensions.add(new Dimension("u:" + user.getId(), properties.getUserPerMinute()));
            dimensions.add(new Dimension("ui:" + user.getId() + ":" + clientIp, properties.getUserPerMinute()));
        } else {
            dimensions.add(new Dimension("ip:" + clientIp, properties.getGuestPerMinute()));
        }

        for (Dimension dimension : dimensions) {
            if (count(dimension.key()) > dimension.cap()) {
                log.warn("AI rate limit exceeded: role={}, dimension={}, cap={}/min, path={}",
                        user != null ? "user" : "guest",
                        anonymize(dimension.key()),
                        dimension.cap(),
                        request.getRequestURI());
                throw new BusinessException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "RATE_LIMITED",
                        "Bạn đã gửi quá nhiều yêu cầu. Vui lòng thử lại sau.");
            }
        }
        return true;
    }

    private CustomUserDetails currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof CustomUserDetails details) {
            return details;
        }
        return null;
    }

    private int count(String key) {
        long now = System.currentTimeMillis() / 1000L;
        if (windows.size() > MAX_TRACKED_WINDOWS) {
            evictExpired(now);
        }
        Window window = windows.computeIfAbsent(key, k -> new Window(now));
        synchronized (window) {
            if (now - window.windowStart >= WINDOW_SECONDS) {
                window.windowStart = now;
                window.count.set(0);
            }
            return window.count.incrementAndGet();
        }
    }

    private void evictExpired(long now) {
        windows.forEach((key, window) -> {
            if (now - window.windowStart >= WINDOW_SECONDS) {
                // Remove only if still expired to avoid dropping an active window.
                windows.computeIfPresent(key,
                        (k, current) -> now - current.windowStart >= WINDOW_SECONDS ? null : current);
            }
        });
    }

    /**
     * Masks the identifier so abuse logs stay useful without leaking full IPs/ids.
     */
    private String anonymize(String key) {
        int colon = key.lastIndexOf(':');
        String prefix = colon < 0 ? key : key.substring(0, colon + 1);
        String value = colon < 0 ? "" : key.substring(colon + 1);
        if (value.length() <= 4) {
            return prefix + "***";
        }
        return prefix + value.substring(0, 4) + "***";
    }

    private record Dimension(String key, int cap) {
    }

    private static final class Window {
        private volatile long windowStart;
        private final AtomicInteger count = new AtomicInteger();

        private Window(long windowStart) {
            this.windowStart = windowStart;
        }
    }
}
