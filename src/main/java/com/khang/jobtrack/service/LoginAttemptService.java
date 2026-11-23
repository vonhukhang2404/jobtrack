package com.khang.jobtrack.service;

import com.khang.jobtrack.config.AppProperties;
import com.khang.jobtrack.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * ログインの失敗回数を数え、続けて 5 回間違えたら 15 分ロックする（パスワードの総当たり対策）。
 * デモ用アカウントは誰でも使うので、ロックしない（ロックされると他の人が使えなくなる）。
 */
@Service
public class LoginAttemptService {

    public static final int MAX_FAILURES = 5;
    public static final int LOCK_MINUTES = 15;

    private final UserRepository userRepository;
    private final AppProperties appProperties;
    private final Clock clock;

    public LoginAttemptService(UserRepository userRepository, AppProperties appProperties, Clock clock) {
        this.userRepository = userRepository;
        this.appProperties = appProperties;
        this.clock = clock;
    }

    @Transactional
    public void recordFailure(String email) {
        if (appProperties.isDemo(email)) {
            return;
        }
        userRepository.findByEmail(UserService.normalizeEmail(email)).ifPresent(user -> {
            int failures = user.getFailedLoginCount() + 1;
            if (failures >= MAX_FAILURES) {
                user.setLockedUntil(LocalDateTime.now(clock).plusMinutes(LOCK_MINUTES));
                failures = 0;
            }
            user.setFailedLoginCount(failures);
        });
    }

    @Transactional
    public void recordSuccess(String email) {
        userRepository.findByEmail(UserService.normalizeEmail(email)).ifPresent(user -> {
            if (user.getFailedLoginCount() != 0 || user.getLockedUntil() != null) {
                user.setFailedLoginCount(0);
                user.setLockedUntil(null);
            }
        });
    }
}
