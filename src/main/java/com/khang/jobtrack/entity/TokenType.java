package com.khang.jobtrack.entity;

import java.time.Duration;

/** メールで送るリンクの種類と、有効期間 */
public enum TokenType {
    VERIFY_EMAIL(Duration.ofHours(24)),     // 会員登録の確認
    RESET_PASSWORD(Duration.ofMinutes(30)); // パスワードの再設定（短め）

    private final Duration validity;

    TokenType(Duration validity) {
        this.validity = validity;
    }

    public Duration getValidity() {
        return validity;
    }
}
