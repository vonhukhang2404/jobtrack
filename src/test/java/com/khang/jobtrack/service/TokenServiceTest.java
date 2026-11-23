package com.khang.jobtrack.service;

import com.khang.jobtrack.entity.TokenType;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.entity.UserToken;
import com.khang.jobtrack.repository.UserTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** メールのリンク用トークンのテスト */
@ExtendWith(MockitoExtension.class)
class TokenServiceTest {

    @Mock
    UserTokenRepository repository;

    TokenService service;

    final ZoneId zone = ZoneId.of("Asia/Tokyo");
    final LocalDateTime now = LocalDateTime.of(2026, 11, 23, 10, 0);

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(now.atZone(zone).toInstant(), zone);
        service = new TokenService(repository, clock);
    }

    @Test
    @DisplayName("発行：DB にはハッシュだけを保存し、期限を付け、古いリンクは無効にする")
    void issueStoresHashOnly() {
        User user = new User();
        String raw = service.issue(user, TokenType.RESET_PASSWORD);

        ArgumentCaptor<UserToken> saved = ArgumentCaptor.forClass(UserToken.class);
        verify(repository).save(saved.capture());
        verify(repository).invalidateAll(any(), eq(TokenType.RESET_PASSWORD), eq(now));
        assertThat(raw).hasSizeGreaterThanOrEqualTo(43);                     // 32 バイトの乱数
        assertThat(saved.getValue().getTokenHash()).isEqualTo(TokenService.hash(raw)).isNotEqualTo(raw);
        assertThat(saved.getValue().getExpiresAt()).isEqualTo(now.plusMinutes(30));
    }

    @Test
    @DisplayName("発行するたびに違うトークンになる")
    void tokensAreRandom() {
        User user = new User();
        assertThat(service.issue(user, TokenType.VERIFY_EMAIL)).isNotEqualTo(service.issue(user, TokenType.VERIFY_EMAIL));
    }

    @Test
    @DisplayName("使う：有効なら使用済みにして持ち主を返す")
    void consumeMarksUsed() {
        User user = new User();
        UserToken token = token(user, now.plusMinutes(10), null);
        when(repository.findByTokenHashAndType(TokenService.hash("abc"), TokenType.VERIFY_EMAIL)).thenReturn(Optional.of(token));

        assertThat(service.consume("abc", TokenType.VERIFY_EMAIL)).containsSame(user);
        assertThat(token.getUsedAt()).isEqualTo(now);
    }

    @Test
    @DisplayName("期限切れ・使用済みのトークンは使えない")
    void expiredOrUsedIsRejected() {
        when(repository.findByTokenHashAndType(TokenService.hash("old"), TokenType.RESET_PASSWORD))
                .thenReturn(Optional.of(token(new User(), now.minusMinutes(1), null)));
        when(repository.findByTokenHashAndType(TokenService.hash("used"), TokenType.RESET_PASSWORD))
                .thenReturn(Optional.of(token(new User(), now.plusMinutes(10), now.minusMinutes(5))));

        assertThat(service.consume("old", TokenType.RESET_PASSWORD)).isEmpty();
        assertThat(service.consume("used", TokenType.RESET_PASSWORD)).isEmpty();
    }

    @Test
    @DisplayName("空・長すぎるトークンは DB を見ずに無効")
    void blankOrTooLong() {
        assertThat(service.peek(null, TokenType.VERIFY_EMAIL)).isEmpty();
        assertThat(service.peek("x".repeat(101), TokenType.VERIFY_EMAIL)).isEmpty();
        verifyNoInteractions(repository);
    }

    private static UserToken token(User user, LocalDateTime expiresAt, LocalDateTime usedAt) {
        UserToken t = new UserToken();
        t.setUser(user);
        t.setExpiresAt(expiresAt);
        t.setUsedAt(usedAt);
        return t;
    }

}
