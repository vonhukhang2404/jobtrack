package com.khang.jobtrack.service;

import com.khang.jobtrack.ai.AiException;
import com.khang.jobtrack.entity.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * AI の 1日の利用回数の上限（無料の API キーの枠を、一人で使い切らないように）。
 * 保存済みの結果を再利用するときは数えない。
 */
@Service
public class AiUsageService {

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;
    private final int dailyLimit;

    public AiUsageService(JdbcTemplate jdbcTemplate, Clock clock,
                          @Value("${ai.daily-limit:30}") int dailyLimit) {
        this.jdbcTemplate = jdbcTemplate;
        this.clock = clock;
        this.dailyLimit = dailyLimit;
    }

    /**
     * 1回分を数える。上限に達していたら AiException。
     * 「数える」と「上限の確認」を 1 つの SQL で行う（同時に押されても上限を超えない）。
     */
    public void consume(User user) {
        List<Integer> counted = jdbcTemplate.queryForList("""
                INSERT INTO ai_usage (user_id, usage_date, count) VALUES (?, ?, 1)
                ON CONFLICT (user_id, usage_date)
                DO UPDATE SET count = ai_usage.count + 1 WHERE ai_usage.count < ?
                RETURNING count
                """, Integer.class, user.getId(), LocalDate.now(clock), dailyLimit);
        if (counted.isEmpty()) {
            throw new AiException("ai.error.dailyLimit", dailyLimit);
        }
    }

    /** 今日使った回数（画面表示用） */
    public int usedToday(User user) {
        List<Integer> rows = jdbcTemplate.queryForList(
                "SELECT count FROM ai_usage WHERE user_id = ? AND usage_date = ?",
                Integer.class, user.getId(), LocalDate.now(clock));
        return rows.isEmpty() ? 0 : rows.get(0);
    }

    public int getDailyLimit() {
        return dailyLimit;
    }
}
