package com.khang.jobtrack.controller;

import com.khang.jobtrack.service.DemoDataService;
import com.khang.jobtrack.service.ReminderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 1日1回の処理（Vercel Cron が毎朝呼ぶ。vercel.json の crons）。
 *   ① デモ用アカウントを元に戻す ② リマインドメール ③ 古いデータの掃除
 * Vercel は「Authorization: Bearer <CRON_SECRET>」を付けて呼ぶので、それ以外は 404 にする。
 */
@RestController
public class CronController {

    private static final Logger log = LoggerFactory.getLogger(CronController.class);

    private final DemoDataService demoDataService;
    private final ReminderService reminderService;
    private final JdbcTemplate jdbc;
    private final String cronSecret;

    public CronController(DemoDataService demoDataService, ReminderService reminderService, JdbcTemplate jdbc,
                          @Value("${app.cron-secret:}") String cronSecret) {
        this.demoDataService = demoDataService;
        this.reminderService = reminderService;
        this.jdbc = jdbc;
        this.cronSecret = cronSecret;
    }

    @GetMapping("/internal/cron/daily")
    public ResponseEntity<Map<String, Object>> daily(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        if (!authorized(authorization)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        demoDataService.reset();
        result.put("demoReset", true);
        result.put("remindersSent", reminderService.sendDailyReminders());
        // 使い終わった・期限切れのリンク、古い AI の回数、7日たってもメール確認していない登録を消す
        result.put("tokensDeleted", jdbc.update(
                "DELETE FROM user_tokens WHERE expires_at < CURRENT_TIMESTAMP - INTERVAL '7 days'"));
        result.put("aiUsageDeleted", jdbc.update(
                "DELETE FROM ai_usage WHERE usage_date < CURRENT_DATE - 30"));
        result.put("unverifiedDeleted", jdbc.update(
                "DELETE FROM users WHERE email_verified = FALSE AND created_at < CURRENT_TIMESTAMP - INTERVAL '7 days'"));
        log.info("cron daily: {}", result);
        return ResponseEntity.ok(result);
    }

    /** 秘密の文字列の比較は、かかる時間で中身を推測されないように MessageDigest.isEqual を使う */
    private boolean authorized(String authorization) {
        if (cronSecret.isBlank() || authorization == null) {
            return false;
        }
        byte[] expected = ("Bearer " + cronSecret).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, authorization.getBytes(StandardCharsets.UTF_8));
    }
}
