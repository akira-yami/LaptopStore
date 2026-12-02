package org.akira.laptopstore.ai.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.security.principal.CustomUserDetails;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Zero-dependency in-memory fixed-window rate limiter for the public AI/chatbot
 * chat endpoints. Keyed by authenticated user id, else guest session id, else
 * client IP. Exceeding the per-caller limit throws a {@link BusinessException}
 * with code {@code RATE_LIMITED} so {@code GlobalExceptionHandler} renders the
 * standard 429 error body.
 */
public class AiRateLimitInterceptor implements HandlerInterceptor {

    private static final long WINDOW_SECONDS = 60L;

    private final AiRateLimitProperties properties;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public AiRateLimitInterceptor(AiRateLimitProperties properties) {
        this.properties = properties;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!properties.isEnabled()) {
            return true;
        }

        String key;
        int cap;
        CustomUserDetails user = currentUser();
        if (user != null) {
            key = "u:" + user.getId();
            cap = properties.getUserPerMinute();
        } else {
            key = guestKey(request);
            cap = properties.getGuestPerMinute();
        }

        if (count(key) > cap) {
            throw new BusinessException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "RATE_LIMITED",
                    "Bạn đã gửi quá nhiều yêu cầu. Vui lòng thử lại sau.");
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

    private String guestKey(HttpServletRequest request) {
        try {
            return "g:" + request.getSession(true).getId();
        } catch (IllegalStateException ex) {
            return "ip:" + request.getRemoteAddr();
        }
    }

    private int count(String key) {
        long now = System.currentTimeMillis() / 1000L;
        Window window = windows.computeIfAbsent(key, k -> new Window(now));
        synchronized (window) {
            if (now - window.windowStart >= WINDOW_SECONDS) {
                window.windowStart = now;
                window.count.set(0);
            }
            return window.count.incrementAndGet();
        }
    }

    private static final class Window {
        private volatile long windowStart;
        private final AtomicInteger count = new AtomicInteger();

        private Window(long windowStart) {
            this.windowStart = windowStart;
        }
    }
}
