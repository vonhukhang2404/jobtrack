package com.khang.jobtrack.inbox;

import com.khang.jobtrack.entity.ApplicationStatus;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * 届いたメールを AI が読んだ結果。
 * ログイン中のセッションに保存するので Serializable（セッションは DB に保存されるため）。
 *
 * @param kind          メールの種類
 * @param company       企業名（分からなければ空）
 * @param position      職種（分からなければ空）
 * @param summaryEasy   やさしい日本語の要約
 * @param summaryNative 母語（ベトナム語・英語）の要約。日本語で使う人は空
 * @param todo          受け取った人がすること
 * @param events        日時のある予定・締切（登録の候補）
 * @param status        このメールから分かる選考の状況（分からなければ null）
 * @param replyNeeded   返信が必要か
 * @param replyBy       返信の締切（なければ null）
 * @param noReply       送信専用のメール（返信してはいけない）
 * @param words         むずかしい言葉
 * @param sessions      説明会の一覧（SESSION_LIST のとき）
 * @param apply         説明会の申し込み方（SESSION_LIST のとき。なければ null）
 */
public record MailAnalysis(MailKind kind, String company, String position, String summaryEasy, String summaryNative,
                           List<String> todo, List<Event> events, ApplicationStatus status,
                           boolean replyNeeded, LocalDate replyBy, boolean noReply, List<Word> words,
                           List<Session> sessions, ApplyRule apply)
        implements Serializable {

    /**
     * 一覧の中の 1 つの説明会
     *
     * @param jlpt           留学生に必要な日本語能力試験のレベル（1=N1 … 5=N5、書いていなければ null）
     * @param minCourseYears 応募できるコースの年数（「4年制のみ」なら 4、なければ null）
     * @param requirement    そのほかの条件（「AWS の学習経験」など。なければ空）
     */
    public record Session(String company, LocalDate date, LocalTime time, String format, String positions,
                          Integer jlpt, Integer minCourseYears, String requirement) implements Serializable {
    }

    /**
     * 申し込み方
     *
     * @param email      申し込み先のメールアドレス（書いていなければ空）
     * @param daysBefore 締切は開催日の何日前か（書いていなければ null）
     * @param time       締切の時刻（なければ null）
     * @param howTo      申し込み方の説明（やさしい日本語）
     */
    public record ApplyRule(String email, Integer daysBefore, LocalTime time, String howTo) implements Serializable {

        /** その説明会の申込締切（日時）。決まりがなければ null */
        public java.time.LocalDateTime deadlineOf(Session s) {
            if (daysBefore == null || s.date() == null) {
                return null;
            }
            return s.date().minusDays(daysBefore).atTime(time == null ? LocalTime.MAX : time);
        }
    }

    /** 企業として登録するものがあるか（お知らせメールで、学校やサイトを「企業」にしないため） */
    public boolean hasSomethingToSave() {
        return !company.isEmpty() || !events.isEmpty() || !sessions.isEmpty();
    }

    /** 予定の種類：面接 / 説明会などのイベント / 締切 */
    public enum EventType { INTERVIEW, EVENT, DEADLINE }

    /**
     * @param time   時刻（なければ null）
     * @param round  何次面接か（面接のとき）
     * @param format ONLINE / OFFLINE（分からなければ空）
     */
    public record Event(EventType type, String title, LocalDate date, LocalTime time, int round, String format)
            implements Serializable {
    }

    /** @param meaning 母語（または やさしい日本語）での意味 */
    public record Word(String word, String reading, String meaning) implements Serializable {
    }
}
