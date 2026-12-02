package com.khang.jobtrack.service;

import com.khang.jobtrack.entity.TokenType;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.entity.UserToken;
import com.khang.jobtrack.repository.UserTokenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/**
 * メールのリンク用トークン（会員登録の確認・パスワード再設定）。
 *  - トークンは 32 バイトの乱数（推測できない）
 *  - DB にはハッシュ（SHA-256）だけを保存する
 *  - 1回だけ使える・期限つき・新しいリンクを作ると古いリンクは無効
 */
@Service
public class TokenService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserTokenRepository userTokenRepository;
    private final Clock clock;

    public TokenService(UserTokenRepository userTokenRepository, Clock clock) {
        this.userTokenRepository = userTokenRepository;
        this.clock = clock;
    }

    /** 新しいトークンを作り、メールに入れる「元の文字列」を返す */
    @Transactional
    public String issue(User user, TokenType type) {
        LocalDateTime now = LocalDateTime.now(clock);
        userTokenRepository.invalidateAll(user.getId(), type, now);

        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        UserToken token = new UserToken();
        token.setUser(user);
        token.setType(type);
        token.setTokenHash(hash(raw));
        token.setExpiresAt(now.plus(type.getValidity()));
        userTokenRepository.save(token);
        return raw;
    }

    /** 有効なトークンなら、その持ち主を返す（まだ使用済みにはしない：パスワード再設定の画面表示用） */
    @Transactional(readOnly = true)
    public Optional<User> peek(String raw, TokenType type) {
        return find(raw, type).map(UserToken::getUser);
    }

    /** 有効なトークンなら使用済みにして、その持ち主を返す */
    @Transactional
    public Optional<User> consume(String raw, TokenType type) {
        Optional<UserToken> token = find(raw, type);
        token.ifPresent(t -> t.setUsedAt(LocalDateTime.now(clock)));
        return token.map(UserToken::getUser);
    }

    /** 直近 1 分以内に同じ種類のリンクを送ったか（メールの連打を防ぐ） */
    public boolean sentRecently(User user, TokenType type) {
        return userTokenRepository.existsByUserIdAndTypeAndCreatedAtAfter(
                user.getId(), type, LocalDateTime.now(clock).minusMinutes(1));
    }

    private Optional<UserToken> find(String raw, TokenType type) {
        if (raw == null || raw.isBlank() || raw.length() > 100) {
            return Optional.empty();
        }
        return userTokenRepository.findByTokenHashAndType(hash(raw), type)
                .filter(t -> t.isUsable(LocalDateTime.now(clock)));
    }

    public static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
