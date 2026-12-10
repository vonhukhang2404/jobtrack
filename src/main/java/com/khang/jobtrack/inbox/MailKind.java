package com.khang.jobtrack.inbox;

/** 届いたメール・案内の種類（AI が判定する） */
public enum MailKind {
    INFO_SESSION,   // 説明会・セミナーの案内
    INTERVIEW,      // 面接の案内・日程
    PASSED,         // 選考の通過・次の選考の案内
    REJECTED,       // 不合格（お見送り）
    OFFER,          // 内定
    SUBMISSION,     // ES・書類・課題の提出のお願い
    NOTICE,         // 就活サイト・学校からのお知らせ（「新着メッセージ」など。選考の連絡ではない）
    SESSION_LIST,   // いくつもの企業の説明会の一覧（学校のキャリアセンターの案内など）
    OTHER;

    /** AI の答えを読む。知らない値は OTHER */
    public static MailKind parse(String s) {
        if (s == null) {
            return OTHER;
        }
        try {
            return valueOf(s.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return OTHER;
        }
    }
}
