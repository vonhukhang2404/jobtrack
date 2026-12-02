package com.khang.jobtrack.service;

import com.khang.jobtrack.common.Messages;
import com.khang.jobtrack.config.AppProperties;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.mail.MailService;
import com.khang.jobtrack.repository.UserRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * メールアドレスの変更。
 *  1. 設定画面で新しいアドレスを入力 → 新しいアドレスに確認リンク、今のアドレスにお知らせを送る
 *  2. リンクを開く → アドレスを変更して、すべての端末をログアウト
 * リンクのトークンは会員登録の確認と同じ作り（乱数 32 バイト、DB には SHA-256 だけ、24 時間・1 回だけ）。
 *
 * テーブル email_changes は JPA のエンティティにせず JDBC で読み書きする。
 * （ddl-auto=validate なので、エンティティにすると DB に表を作る前にデプロイしたとき、アプリ全体が起動しなくなる）
 */
@Service
public class EmailChangeService {

    public enum RequestResult { SENT, SAME_EMAIL, TAKEN, TOO_SOON }

    public enum ConfirmStatus { CHANGED, INVALID, TAKEN }

    /** 変更の結果。CHANGED のとき、前のアドレス（ログイン中のセッションを消すため）を持つ */
    public record Confirmation(ConfirmStatus status, String oldEmail) {
    }

    static final Duration VALIDITY = Duration.ofHours(24);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcTemplate jdbc;
    private final UserRepository userRepository;
    private final MailService mailService;
    private final Messages messages;
    private final AppProperties appProperties;
    private final Clock clock;

    public EmailChangeService(JdbcTemplate jdbc, UserRepository userRepository, MailService mailService,
                              Messages messages, AppProperties appProperties, Clock clock) {
        this.jdbc = jdbc;
        this.userRepository = userRepository;
        this.mailService = mailService;
        this.messages = messages;
        this.appProperties = appProperties;
        this.clock = clock;
    }

    /** 変更の申請。メールが送れなかったときは MailException（申請も取り消される） */
    @Transactional
    public RequestResult request(User user, String rawNewEmail) {
        String newEmail = UserService.normalizeEmail(rawNewEmail);
        if (newEmail.equals(user.getEmail())) {
            return RequestResult.SAME_EMAIL;
        }
        if (userRepository.existsByEmail(newEmail)) {
            return RequestResult.TAKEN;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        Integer recent = jdbc.queryForObject(
                "SELECT count(*) FROM email_changes WHERE user_id = ? AND created_at > ?",
                Integer.class, user.getId(), now.minusMinutes(1));
        if (recent != null && recent > 0) {
            return RequestResult.TOO_SOON;   // メールの連打を防ぐ
        }
        // 前に申請したリンクは使えなくする
        jdbc.update("UPDATE email_changes SET used_at = ? WHERE user_id = ? AND used_at IS NULL", now, user.getId());

        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbc.update("INSERT INTO email_changes (user_id, new_email, token_hash, expires_at, created_at) VALUES (?, ?, ?, ?, ?)",
                user.getId(), newEmail, TokenService.hash(raw), now.plus(VALIDITY), now);

        Locale locale = Locale.forLanguageTag(user.getLocale());
        String link = appProperties.baseUrl() + "/email/confirm?token=" + raw;
        // 新しいアドレス：確認リンク
        mailService.send(newEmail, user.getName(),
                messages.getIn(locale, "mail.emailChange.subject"),
                messages.getIn(locale, "mail.emailChange.body", user.getName(), link));
        // 今のアドレス：お知らせ（乗っ取りに気づけるように）
        mailService.send(user.getEmail(), user.getName(),
                messages.getIn(locale, "mail.emailChangeNotice.subject"),
                messages.getIn(locale, "mail.emailChangeNotice.body", user.getName(), newEmail));
        return RequestResult.SENT;
    }

    /** リンクを開いたとき。有効なら アドレスを変更する */
    @Transactional
    public Confirmation confirm(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > 100) {
            return new Confirmation(ConfirmStatus.INVALID, null);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT ec.id, ec.user_id, ec.new_email, u.email AS old_email
                FROM email_changes ec JOIN users u ON u.id = ec.user_id
                WHERE ec.token_hash = ? AND ec.used_at IS NULL AND ec.expires_at > ?
                FOR UPDATE OF ec
                """, TokenService.hash(raw), now);
        if (rows.isEmpty()) {
            return new Confirmation(ConfirmStatus.INVALID, null);
        }
        Map<String, Object> row = rows.get(0);
        long userId = ((Number) row.get("user_id")).longValue();
        String newEmail = (String) row.get("new_email");
        String oldEmail = (String) row.get("old_email");

        // このユーザーの申請はすべて使用済みに（同じリンクは 2 回使えない）
        jdbc.update("UPDATE email_changes SET used_at = ? WHERE user_id = ? AND used_at IS NULL", now, userId);
        // 申請のあとに、ほかの人がそのアドレスで登録していたら変更しない
        if (userRepository.existsByEmail(newEmail)) {
            return new Confirmation(ConfirmStatus.TAKEN, null);
        }
        // リンクを開けた＝新しいアドレスを受け取れる、なので確認済みにする
        jdbc.update("UPDATE users SET email = ?, email_verified = TRUE WHERE id = ?", newEmail, userId);
        return new Confirmation(ConfirmStatus.CHANGED, oldEmail);
    }
}
