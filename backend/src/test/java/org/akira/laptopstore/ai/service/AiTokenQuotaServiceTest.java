package org.akira.laptopstore.ai.service;

import org.akira.laptopstore.ai.config.AiTokenQuotaProperties;
import org.akira.laptopstore.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiTokenQuotaServiceTest {

    private AiTokenQuotaProperties properties(long perUser, long global) {
        AiTokenQuotaProperties properties = new AiTokenQuotaProperties();
        properties.setDailyPerUser(perUser);
        properties.setDailyGlobal(global);
        return properties;
    }

    @Test
    @DisplayName("Vượt quota token/ngày của user trả BusinessException 429 với mã AI_QUOTA_EXCEEDED")
    void perUserQuotaExceededThrows429WithDedicatedCode() {
        AiTokenQuotaService service = new AiTokenQuotaService(properties(100, 1_000_000));

        assertThatCode(() -> service.checkQuota(7L)).doesNotThrowAnyException();
        service.recordUsage(7L, 100);

        assertThatThrownBy(() -> service.checkQuota(7L))
                .isInstanceOfSatisfying(BusinessException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(ex.getCode()).isEqualTo(AiTokenQuotaService.QUOTA_EXCEEDED_CODE);
                });

        // A different user still has budget.
        assertThatCode(() -> service.checkQuota(8L)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Trần tổng toàn hệ thống/ngày chặn mọi caller với mã AI_QUOTA_EXCEEDED")
    void globalQuotaExceededThrowsForEveryCaller() {
        AiTokenQuotaService service = new AiTokenQuotaService(properties(1_000_000, 50));

        service.recordUsage(1L, 50);

        assertThatThrownBy(() -> service.checkQuota(2L))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(AiTokenQuotaService.QUOTA_EXCEEDED_CODE));
        assertThatThrownBy(() -> service.checkQuota(null))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("Bộ đếm reset khi sang ngày UTC mới")
    void countersResetOnNewUtcDay() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T23:59:00Z"));
        AiTokenQuotaService service = new AiTokenQuotaService(properties(100, 1_000_000), clock);

        service.recordUsage(5L, 100);
        assertThatThrownBy(() -> service.checkQuota(5L)).isInstanceOf(BusinessException.class);

        clock.advanceTo(Instant.parse("2026-01-02T00:05:00Z"));
        assertThatCode(() -> service.checkQuota(5L)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("estimateTokens xấp xỉ ký tự/4 và luôn tối thiểu 1")
    void estimateTokensApproximatesCharsOverFour() {
        AiTokenQuotaService service = new AiTokenQuotaService(properties(100, 100));

        assertThat(service.estimateTokens("12345678", "")).isEqualTo(2L); // 8 chars / 4
        assertThat(service.estimateTokens("", "")).isEqualTo(1L);
        assertThat(service.estimateTokens("abc", null)).isEqualTo(1L); // ceil(3/4)
    }

    @Test
    @DisplayName("Quota tắt thì không bao giờ chặn")
    void disabledQuotaNeverBlocks() {
        AiTokenQuotaProperties properties = properties(1, 1);
        properties.setEnabled(false);
        AiTokenQuotaService service = new AiTokenQuotaService(properties);

        service.recordUsage(1L, 1_000_000);
        assertThatCode(() -> service.checkQuota(1L)).doesNotThrowAnyException();
    }

    /** Minimal mutable clock for day-rollover testing. */
    private static final class MutableClock extends Clock {
        private volatile Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        private void advanceTo(Instant next) {
            this.instant = next;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
