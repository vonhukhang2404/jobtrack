package com.khang.jobtrack.validation;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 入力の上限をまとめた場所（フォーム・コントローラー・テストで同じ値を使う）。
 * HTML の maxlength / min / max もこの値に合わせている。
 */
public final class InputLimits {

    /** メモ・面接メモ */
    public static final int MEMO = 2000;
    /** 求人票の本文（AI に送る量の上限。資料の取り込みと同じ） */
    public static final int JD_TEXT = 20000;
    /** 何次面接か */
    public static final int ROUND_MAX = 20;
    /** シフト 1 回の長さ（時間） */
    public static final int SHIFT_MAX_HOURS = 24;
    /** 日付として受け付ける年の範囲。20266 年や 0001 年のような打ち間違いを防ぐ */
    public static final int MIN_YEAR = 2000;
    public static final int MAX_YEAR = 2100;
    /** BCrypt が扱えるのは 72 バイトまで（全角だと 24 文字） */
    public static final int PASSWORD_BYTES = 72;

    private InputLimits() {
    }

    public static boolean inRange(LocalDate date) {
        return date == null || (date.getYear() >= MIN_YEAR && date.getYear() <= MAX_YEAR);
    }

    public static boolean inRange(LocalDateTime dateTime) {
        return dateTime == null || inRange(dateTime.toLocalDate());
    }
}
