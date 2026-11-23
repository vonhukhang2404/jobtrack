package com.khang.jobtrack.service;

import com.khang.jobtrack.config.AppProperties;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** ログインの失敗回数とロックのテスト */
@ExtendWith(MockitoExtension.class)
class LoginAttemptServiceTest {

    @Mock
    UserRepository userRepository;

    LoginAttemptService service;
    final LocalDateTime now = LocalDateTime.of(2026, 11, 23, 10, 0);
    final ZoneId zone = ZoneId.of("Asia/Tokyo");

    @BeforeEach
    void setUp() {
        service = new LoginAttemptService(userRepository, new AppProperties("", "demo@jobtrack.local"),
                Clock.fixed(now.atZone(zone).toInstant(), zone));
    }

    @Test
    @DisplayName("5回続けて間違えると 15 分ロック（回数は 0 に戻る）")
    void locksAfterFiveFailures() {
        User user = new User();
        when(userRepository.findByEmail("taro@example.com")).thenReturn(Optional.of(user));

        for (int i = 0; i < 4; i++) {
            service.recordFailure("Taro@Example.com ");   // 大文字・空白も同じ人
        }
        assertThat(user.getFailedLoginCount()).isEqualTo(4);
        assertThat(user.isLocked(now)).isFalse();

        service.recordFailure("taro@example.com");
        assertThat(user.isLocked(now)).isTrue();
        assertThat(user.getLockedUntil()).isEqualTo(now.plusMinutes(15));
        assertThat(user.getFailedLoginCount()).isZero();
        assertThat(user.isLocked(now.plusMinutes(15))).isFalse();
    }

    @Test
    @DisplayName("成功したら回数とロックを戻す")
    void successResets() {
        User user = new User();
        user.setFailedLoginCount(3);
        user.setLockedUntil(now.minusMinutes(1));
        when(userRepository.findByEmail("taro@example.com")).thenReturn(Optional.of(user));

        service.recordSuccess("taro@example.com");
        assertThat(user.getFailedLoginCount()).isZero();
        assertThat(user.getLockedUntil()).isNull();
    }

    @Test
    @DisplayName("お試し用アカウントはロックしない（誰でも使うため）")
    void demoIsNeverLocked() {
        service.recordFailure("demo@jobtrack.local");
        verifyNoInteractions(userRepository);
    }
}
