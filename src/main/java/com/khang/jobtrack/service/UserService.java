package com.khang.jobtrack.service;

import com.khang.jobtrack.dto.RegisterForm;
import com.khang.jobtrack.entity.TokenType;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

/** 会員（登録・メール確認・パスワード・設定・退会） */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder, TokenService tokenService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
    }

    /** メールアドレスは前後の空白を取り、小文字にそろえる（Taro@Example.com と taro@example.com を同じにする） */
    public static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    public boolean isEmailTaken(String email) {
        return userRepository.existsByEmail(normalizeEmail(email));
    }

    /** 会員登録（メール確認前なので、まだログインはできない） */
    @Transactional
    public User register(RegisterForm form, String language) {
        User user = new User();
        user.setName(form.getName().trim());
        user.setEmail(normalizeEmail(form.getEmail()));
        user.setPasswordHash(passwordEncoder.encode(form.getPassword()));
        user.setEmailVerified(false);
        user.setLocale(language);
        return userRepository.save(user);
    }

    public User findByEmail(String email) {
        return userRepository.findByEmail(normalizeEmail(email))
                .orElseThrow(() -> new IllegalStateException("User not found"));
    }

    public Optional<User> findOptionalByEmail(String email) {
        return userRepository.findByEmail(normalizeEmail(email));
    }

    /** メールのリンクを押した → 確認済みにする */
    @Transactional
    public boolean verifyEmail(String token) {
        return tokenService.consume(token, TokenType.VERIFY_EMAIL)
                .map(user -> {
                    User managed = userRepository.findById(user.getId()).orElseThrow();
                    managed.setEmailVerified(true);
                    return true;
                })
                .orElse(false);
    }

    /** パスワード再設定のリンクから新しいパスワードを設定する。成功したらその会員を返す */
    @Transactional
    public Optional<User> resetPassword(String token, String newPassword) {
        return tokenService.consume(token, TokenType.RESET_PASSWORD)
                .map(user -> {
                    User managed = userRepository.findById(user.getId()).orElseThrow();
                    managed.setPasswordHash(passwordEncoder.encode(newPassword));
                    managed.setEmailVerified(true);   // メールを受け取れた = 本人のアドレス
                    managed.setFailedLoginCount(0);   // ロックも解除
                    managed.setLockedUntil(null);
                    return managed;
                });
    }

    public boolean passwordMatches(User user, String rawPassword) {
        return rawPassword != null && passwordEncoder.matches(rawPassword, user.getPasswordHash());
    }

    @Transactional
    public void changePassword(User user, String newPassword) {
        User managed = userRepository.findById(user.getId()).orElseThrow();
        managed.setPasswordHash(passwordEncoder.encode(newPassword));
    }

    @Transactional
    public void updateProfile(User user, String name, String locale, boolean reminderEnabled) {
        User managed = userRepository.findById(user.getId()).orElseThrow();
        managed.setName(name.trim());
        managed.setLocale(locale);
        managed.setReminderEnabled(reminderEnabled);
    }

    /** 退会：会員を消すと、企業・応募・面接・タスク・シフト・AIの結果も一緒に消える（ON DELETE CASCADE） */
    @Transactional
    public void delete(User user) {
        userRepository.deleteById(user.getId());
    }
}
