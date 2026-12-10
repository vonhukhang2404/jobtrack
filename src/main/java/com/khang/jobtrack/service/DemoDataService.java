package com.khang.jobtrack.service;

import com.khang.jobtrack.config.AppProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.concurrent.atomic.AtomicReference;
import java.util.List;

/**
 * デモ用アカウントのデータを毎日元に戻す（誰でも使えるので、消されたり書き換えられたりするため）。
 * 日付は「今日」を基準に作る → いつ見ても「近い面接」「締切が近いタスク」「週28時間超え」が表示される。
 */
@Service
public class DemoDataService {

    /** "password123" の BCrypt（03_seed.sql と同じ） */
    static final String DEMO_PASSWORD_HASH = "$2a$10$6KrDFGEPP4QLaXtLLyExA.3AmEQHvYZnCGUBtfuza4n7Ty1t5scP2";

    private final JdbcTemplate jdbc;
    private final AppProperties appProperties;
    private final Clock clock;

    public DemoDataService(JdbcTemplate jdbc, AppProperties appProperties, Clock clock) {
        this.jdbc = jdbc;
        this.appProperties = appProperties;
        this.clock = clock;
    }

    /** 画面の「デモのデータを元に戻す」：続けて押せないように、前回から 1 分あける（全員で 1 つ） */
    static final Duration MANUAL_RESET_INTERVAL = Duration.ofMinutes(1);
    private final AtomicReference<Instant> lastManualReset = new AtomicReference<>(Instant.EPOCH);

    /** 毎朝の cron：データも AI の利用回数も元に戻す */
    @Transactional
    public void reset() {
        doReset(true);
    }

    /**
     * 展示会などで、お試し用アカウントのデータがほかの人に消された・変えられたときに、画面から元に戻す。
     * AI の利用回数は戻さない（このボタンで 1 日の上限をこえて AI を使えないように）。
     * @return 戻したら true、1 分以内にだれかが戻していたら false
     */
    @Transactional
    public boolean resetByDemoUser() {
        Instant now = clock.instant();
        Instant last = lastManualReset.get();
        if (now.isBefore(last.plus(MANUAL_RESET_INTERVAL)) || !lastManualReset.compareAndSet(last, now)) {
            return false;
        }
        doReset(false);
        return true;
    }

    private void doReset(boolean clearAiUsage) {
        LocalDate today = LocalDate.now(clock);
        long userId = resetUser();

        // 会社を消すと、応募・面接・タスク・AIの結果も一緒に消える（ON DELETE CASCADE）
        jdbc.update("DELETE FROM companies WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM part_time_shifts WHERE user_id = ?", userId);
        if (clearAiUsage) {
            jdbc.update("DELETE FROM ai_usage WHERE user_id = ?", userId);
        }
        jdbc.update("DELETE FROM user_tokens WHERE user_id = ?", userId);

        long sakura = company(userId, "サクラシステム株式会社", "IT", "https://example.com/sakura", "大阪本社。Java案件が多い");
        long naniwa = company(userId, "ナニワソフト株式会社", "IT", "https://example.com/naniwa", "ベトナム拠点あり");
        long mirai = company(userId, "ミライデータ株式会社", "IT", "https://example.com/mirai", "AI・データ分析");
        long kansai = company(userId, "カンサイ物流株式会社", "物流", "https://example.com/kansai", "社内SE募集");
        long umeda = company(userId, "ウメダ銀行", "金融", "https://example.com/umeda", null);

        application(sakura, "インターン（夏）", "REJECTED", today.minusDays(120), null);
        long java = application(sakura, "Javaエンジニア（本選考）", "SECOND_INTERVIEW", today.minusDays(40),
                "【業務内容】Spring Bootを用いた業務系Webシステムの開発\n【必須】Java、SQLの基礎知識\n"
                        + "【歓迎】Git、AWSの利用経験\n【選考】書類選考→一次面接→二次面接→最終面接");
        long se = application(naniwa, "システムエンジニア", "FIRST_INTERVIEW", today.minusDays(25), null);
        long ai = application(mirai, "AIエンジニア", "DOCUMENT", today.minusDays(14), null);
        application(kansai, "社内SE", "ENTRY", today.minusDays(7), null);
        long bank = application(umeda, "ITエンジニア", "NOT_APPLIED", null, null);

        interview(java, 1, today.minusDays(14).atTime(14, 0), "ONLINE", "PASSED", "志望動機を深掘りされた。OOPの説明は良かった");
        LocalDateTime second = today.plusDays(3).atTime(10, 0);
        interview(java, 2, second, "OFFLINE", "PENDING", null);
        interview(se, 1, today.plusDays(1).atTime(13, 0), "ONLINE", "PENDING", null);
        interview(ai, 1, today.plusDays(10).atTime(15, 0), "ONLINE", "PENDING", null);

        task(java, "ES提出", today.minusDays(40), true);
        task(java, "適性検査（SPI）受検", today.minusDays(30), true);
        task(java, "二次面接の逆質問を準備", today.plusDays(2), false);
        task(se, "一次面接の自己紹介を練習", today, false);
        task(ai, "ポートフォリオURL提出", today.plusDays(5), false);
        task(bank, "エントリーシート作成", today.minusDays(1), false);   // 期限切れの例

        jdbc.update("INSERT INTO ai_results (application_id, type, input_text, output_text) VALUES (?, 'JD_SUMMARY', ?, ?)",
                java, "（求人票の本文）",
                "必要スキル：Java、SQL、Spring Boot\n準備ポイント：DB設計の経験、チーム開発でのGit利用を説明できるようにする");

        // シフト：① 二次面接と重なる ② 来週は 29 時間（28時間を超える）③ 再来週は 2 時間
        String shop = "ローソン 今里店";
        shift(userId, shop, second.toLocalDate().atTime(9, 0), second.toLocalDate().atTime(13, 0), "面接と重複（テスト用）");
        LocalDate nextMonday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        for (int d = 0; d < 5; d++) {
            LocalDate day = nextMonday.plusDays(d);
            shift(userId, shop, day.atTime(17, 0), day.atTime(22, 0), null);
        }
        shift(userId, shop, nextMonday.plusDays(5).atTime(12, 0), nextMonday.plusDays(5).atTime(16, 0), "週28時間を超える（テスト用）");
        shift(userId, shop, nextMonday.plusDays(7).atTime(12, 0), nextMonday.plusDays(7).atTime(14, 0), null);
    }

    /** デモ用の会員を初期状態に戻す（なければ作る）。id は変えない（ログイン中の人がいても困らないように） */
    private long resetUser() {
        String email = appProperties.getDemoEmail();
        List<Long> ids = jdbc.queryForList("SELECT id FROM users WHERE email = ?", Long.class, email);
        if (ids.isEmpty()) {
            return jdbc.queryForObject("""
                    INSERT INTO users (name, email, password_hash, email_verified, locale, reminder_enabled)
                    VALUES ('Demo User', ?, ?, TRUE, 'ja', FALSE) RETURNING id
                    """, Long.class, email, DEMO_PASSWORD_HASH);
        }
        jdbc.update("""
                UPDATE users SET name = 'Demo User', password_hash = ?, email_verified = TRUE, locale = 'ja',
                                 reminder_enabled = FALSE, failed_login_count = 0, locked_until = NULL
                WHERE id = ?
                """, DEMO_PASSWORD_HASH, ids.get(0));
        return ids.get(0);
    }

    private long company(long userId, String name, String industry, String url, String memo) {
        return jdbc.queryForObject(
                "INSERT INTO companies (user_id, name, industry, url, memo) VALUES (?, ?, ?, ?, ?) RETURNING id",
                Long.class, userId, name, industry, url, memo);
    }

    private long application(long companyId, String position, String status, LocalDate appliedAt, String jd) {
        return jdbc.queryForObject("""
                INSERT INTO applications (company_id, position, status, applied_at, jd_text)
                VALUES (?, ?, ?, ?, ?) RETURNING id
                """, Long.class, companyId, position, status, appliedAt, jd);
    }

    private void interview(long applicationId, int round, LocalDateTime at, String format, String result, String notes) {
        jdbc.update("INSERT INTO interviews (application_id, round, scheduled_at, format, result, notes) VALUES (?, ?, ?, ?, ?, ?)",
                applicationId, round, Timestamp.valueOf(at), format, result, notes);
    }

    private void task(long applicationId, String title, LocalDate due, boolean done) {
        jdbc.update("INSERT INTO tasks (application_id, title, due_date, done) VALUES (?, ?, ?, ?)",
                applicationId, title, due, done);
    }

    private void shift(long userId, String workplace, LocalDateTime start, LocalDateTime end, String memo) {
        jdbc.update("INSERT INTO part_time_shifts (user_id, workplace, start_at, end_at, memo) VALUES (?, ?, ?, ?, ?)",
                userId, workplace, Timestamp.valueOf(start), Timestamp.valueOf(end), memo);
    }
}
