package com.khang.jobtrack.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/** IP ごとの送信回数の制限 */
class RateLimitFilterTest {

    /** テスト用の時計（進められる） */
    static class MovingClock extends Clock {
        final AtomicLong millis = new AtomicLong(Instant.parse("2026-12-14T01:00:00Z").toEpochMilli());

        @Override public ZoneId getZone() { return ZoneId.of("Asia/Tokyo"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(millis.get()); }
        void advance(Duration d) { millis.addAndGet(d.toMillis()); }
    }

    @Test
    @DisplayName("上限までは通し、超えたら止める。時間がたてばまた通す。IP ごとに別々に数える")
    void window() {
        MovingClock clock = new MovingClock();
        RateLimitFilter filter = new RateLimitFilter(clock);
        for (int i = 0; i < RateLimitFilter.MAIL.max(); i++) {
            assertThat(filter.allow(RateLimitFilter.MAIL, "1.1.1.1")).isTrue();
        }
        assertThat(filter.allow(RateLimitFilter.MAIL, "1.1.1.1")).isFalse();
        assertThat(filter.allow(RateLimitFilter.MAIL, "2.2.2.2")).isTrue();     // 別の IP
        assertThat(filter.allow(RateLimitFilter.LOGIN, "1.1.1.1")).isTrue();    // 別のルール
        clock.advance(RateLimitFilter.MAIL.window().plusSeconds(1));
        assertThat(filter.allow(RateLimitFilter.MAIL, "1.1.1.1")).isTrue();
    }

    @Test
    @DisplayName("対象は POST の ログイン・登録・再設定・再送 だけ")
    void rules() {
        assertThat(RateLimitFilter.ruleFor("POST", "/login")).isEqualTo(RateLimitFilter.LOGIN);
        assertThat(RateLimitFilter.ruleFor("POST", "/password/forgot")).isEqualTo(RateLimitFilter.MAIL);
        assertThat(RateLimitFilter.ruleFor("GET", "/login")).isNull();
        assertThat(RateLimitFilter.ruleFor("POST", "/companies")).isNull();
    }
}
