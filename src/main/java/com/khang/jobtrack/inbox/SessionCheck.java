package com.khang.jobtrack.inbox;

import com.khang.jobtrack.service.StudentProfileService;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 説明会に申し込めるかを判定する（AI ではなくコードで。毎回同じ結果になるように）。
 *
 * 判定の順番：
 *   1. もう終わった（開催日が今日より前）            → PAST
 *   2. 申込締切が過ぎた                             → CLOSED
 *   3. 日本語のレベル・コースの年数が足りない         → NG
 *   4. 自分の情報が未設定で判定できない              → UNKNOWN
 *   5. そのほかの条件がある（AWS の経験など）         → CHECK（自分で確認）
 *   6. それ以外                                      → OK
 */
public final class SessionCheck {

    private SessionCheck() {
    }

    public enum Verdict { OK, CHECK, UNKNOWN, NG, CLOSED, PAST }

    /** 判定の理由（画面でメッセージにする。key と引数） */
    public record Reason(String key, Object arg) implements Serializable {
    }

    public record Result(Verdict verdict, List<Reason> reasons, LocalDateTime deadline) implements Serializable {

        /** 最初からチェックを入れておくか（条件が合わないもの・終わったもの・締切済み以外） */
        public boolean preselect() {
            return verdict == Verdict.OK || verdict == Verdict.CHECK || verdict == Verdict.UNKNOWN;
        }
    }

    public static Result check(MailAnalysis.Session s, MailAnalysis.ApplyRule rule,
                               StudentProfileService.Profile me, LocalDateTime now) {
        LocalDateTime deadline = rule == null ? null : rule.deadlineOf(s);
        List<Reason> reasons = new ArrayList<>();
        if (s.date() != null && s.date().isBefore(now.toLocalDate())) {
            return new Result(Verdict.PAST, List.of(new Reason("session.why.past", null)), deadline);
        }
        if (deadline != null && now.isAfter(deadline)) {
            return new Result(Verdict.CLOSED, List.of(new Reason("session.why.closed", null)), deadline);
        }
        boolean ng = false;
        boolean unknown = false;
        if (s.jlpt() != null) {
            Integer mine = me.jlptLevel();
            if (mine == null) {
                unknown = true;
                reasons.add(new Reason("session.why.jlptUnknown", s.jlpt()));
            } else if (mine > s.jlpt()) {
                ng = true;
                reasons.add(new Reason("session.why.jlptNg", s.jlpt()));
            } else {
                reasons.add(new Reason("session.why.jlptOk", s.jlpt()));
            }
        }
        if (s.minCourseYears() != null) {
            Integer mine = me.courseYears();
            if (mine == null) {
                unknown = true;
                reasons.add(new Reason("session.why.courseUnknown", s.minCourseYears()));
            } else if (mine < s.minCourseYears()) {
                ng = true;
                reasons.add(new Reason("session.why.courseNg", s.minCourseYears()));
            } else {
                reasons.add(new Reason("session.why.courseOk", s.minCourseYears()));
            }
        }
        boolean other = s.requirement() != null && !s.requirement().isBlank();
        if (other) {
            reasons.add(new Reason("session.why.other", s.requirement()));
        }
        Verdict v = ng ? Verdict.NG : unknown ? Verdict.UNKNOWN : other ? Verdict.CHECK : Verdict.OK;
        return new Result(v, reasons, deadline);
    }
}
