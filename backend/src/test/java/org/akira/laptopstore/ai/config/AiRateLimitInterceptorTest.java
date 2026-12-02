package org.akira.laptopstore.ai.config;

import org.akira.laptopstore.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for the real-IP keying, off-by-one boundary and trusted-proxy
 * handling of {@link AiRateLimitInterceptor}, exercised without the MVC stack.
 */
class AiRateLimitInterceptorTest {

    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private AiRateLimitProperties properties(int guestPerMinute, List<String> trustedProxies) {
        AiRateLimitProperties properties = new AiRateLimitProperties();
        properties.setGuestPerMinute(guestPerMinute);
        properties.setTrustedProxies(trustedProxies);
        return properties;
    }

    private MockHttpServletRequest request(String remoteAddr, String cfConnectingIp) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/chatbot/chat");
        request.setRemoteAddr(remoteAddr);
        if (cfConnectingIp != null) {
            request.addHeader("CF-Connecting-IP", cfConnectingIp);
        }
        return request;
    }

    @Test
    @DisplayName("Request thứ (cap+1) của guest bị chặn với 429 RATE_LIMITED; đúng cap request đầu vẫn qua")
    void guestIsBlockedExactlyOnRequestCapPlusOne() {
        AiRateLimitInterceptor interceptor = new AiRateLimitInterceptor(properties(3, List.of()));

        for (int i = 1; i <= 3; i++) {
            assertThat(interceptor.preHandle(request("203.0.113.9", null), response, new Object()))
                    .as("request #%d within cap must pass", i)
                    .isTrue();
        }

        assertThatThrownBy(() -> interceptor.preHandle(request("203.0.113.9", null), response, new Object()))
                .isInstanceOfSatisfying(BusinessException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(ex.getCode()).isEqualTo("RATE_LIMITED");
                });
    }

    @Test
    @DisplayName("Qua trusted proxy: khóa theo IP thật trong CF-Connecting-IP nên hai IP thật khác nhau không dùng chung quota")
    void realClientIpFromTrustedProxyIsolatesCounters() {
        AiRateLimitInterceptor interceptor = new AiRateLimitInterceptor(properties(1, List.of("10.0.0.1")));

        // Same proxy peer (10.0.0.1), two distinct real clients -> independent counters.
        assertThat(interceptor.preHandle(request("10.0.0.1", "198.51.100.1"), response, new Object())).isTrue();
        assertThat(interceptor.preHandle(request("10.0.0.1", "198.51.100.2"), response, new Object())).isTrue();

        // First client's second request trips its own cap of 1.
        assertThatThrownBy(() -> interceptor.preHandle(request("10.0.0.1", "198.51.100.1"), response, new Object()))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("Không qua trusted proxy: CF-Connecting-IP bị bỏ qua, khóa theo remote addr nên header giả không né được")
    void forwardingHeaderIgnoredWhenPeerNotTrusted() {
        AiRateLimitInterceptor interceptor = new AiRateLimitInterceptor(properties(1, List.of()));

        // Untrusted peer sends spoofed CF header with different IPs; both collapse to
        // the real remote address, so the second request trips the cap of 1.
        assertThat(interceptor.preHandle(request("203.0.113.50", "198.51.100.1"), response, new Object())).isTrue();
        assertThatThrownBy(() -> interceptor.preHandle(request("203.0.113.50", "198.51.100.2"), response, new Object()))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("RATE_LIMITED"));
    }

    @Test
    @DisplayName("Rate limit tắt thì mọi request đều đi qua")
    void disabledLimiterAllowsEverything() {
        AiRateLimitProperties properties = properties(1, List.of());
        properties.setEnabled(false);
        AiRateLimitInterceptor interceptor = new AiRateLimitInterceptor(properties);

        for (int i = 0; i < 5; i++) {
            assertThat(interceptor.preHandle(request("203.0.113.1", null), response, new Object())).isTrue();
        }
    }
}
