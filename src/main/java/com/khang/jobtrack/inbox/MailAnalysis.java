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
 */
public record MailAnalysis(MailKind kind, String company, String position, String summaryEasy, String summaryNative,
                           List<String> todo, List<Event> events, ApplicationStatus status,
                           boolean replyNeeded, LocalDate replyBy, boolean noReply, List<Word> words)
        implements Serializable {

    /** 企業として登録するものがあるか（お知らせメールで、学校やサイトを「企業」にしないため） */
    public boolean hasSomethingToSave() {
        return !company.isEmpty() || !events.isEmpty();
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
