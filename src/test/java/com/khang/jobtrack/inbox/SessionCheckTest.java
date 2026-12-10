package com.khang.jobtrack.inbox;

import com.khang.jobtrack.service.StudentProfileService.Profile;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static com.khang.jobtrack.inbox.SessionCheck.Verdict.*;
import static org.assertj.core.api.Assertions.assertThat;

/** 説明会に申し込めるかの判定（コードで決める） */
class SessionCheckTest {

    static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 1, 0);
    static final MailAnalysis.ApplyRule WEEK_BEFORE = new MailAnalysis.ApplyRule("c@ecc.ac.jp", 7, LocalTime.of(15, 30), "");
    static final Profile N2_4YEARS = new Profile("N2", 4, "2240624", "IT4A");

    static MailAnalysis.Session session(LocalDate date, Integer jlpt, Integer course, String req) {
        return new MailAnalysis.Session("A社", date, LocalTime.of(15, 30), "OFFLINE", "SE", jlpt, course, req);
    }

    SessionCheck.Verdict verdict(MailAnalysis.Session s, Profile me) {
        return SessionCheck.check(s, WEEK_BEFORE, me, NOW).verdict();
    }

    @Test
    @DisplayName("終わった説明会・申込締切が過ぎた説明会（1週間前15:30）")
    void pastAndClosed() {
        assertThat(verdict(session(LocalDate.of(2026, 12, 7), 2, null, ""), N2_4YEARS)).isEqualTo(PAST);
        // 12/15 の 1 週間前 = 12/8 15:30 → 過ぎている
        assertThat(verdict(session(LocalDate.of(2026, 12, 15), null, null, ""), N2_4YEARS)).isEqualTo(CLOSED);
        // 12/18 15:30 が締切の説明会は、12/11 にはまだ申し込める
        SessionCheck.Result r = SessionCheck.check(session(LocalDate.of(2026, 12, 25), 2, null, ""), WEEK_BEFORE, N2_4YEARS, NOW);
        assertThat(r.verdict()).isEqualTo(OK);
        assertThat(r.deadline()).isEqualTo(LocalDateTime.of(2026, 12, 18, 15, 30));
    }

    @Test
    @DisplayName("日本語：N2 の人は N2以上 OK・N1以上 NG。コース：4年制の人は 4年制のみ OK、3年制は NG")
    void jlptAndCourse() {
        LocalDate later = LocalDate.of(2027, 1, 25);
        assertThat(verdict(session(later, 2, null, ""), N2_4YEARS)).isEqualTo(OK);
        assertThat(verdict(session(later, 1, null, ""), N2_4YEARS)).isEqualTo(NG);
        assertThat(verdict(session(later, 2, 4, ""), N2_4YEARS)).isEqualTo(OK);
        assertThat(verdict(session(later, 2, 4, ""), new Profile("N1", 3, "", ""))).isEqualTo(NG);
        assertThat(verdict(session(later, 2, null, ""), new Profile("NONE", 4, "", ""))).isEqualTo(NG);
    }

    @Test
    @DisplayName("未設定なら判定しない（UNKNOWN）、そのほかの条件は自分で確認（CHECK）、NG が一番強い")
    void unknownAndCheck() {
        LocalDate later = LocalDate.of(2027, 1, 25);
        assertThat(verdict(session(later, 2, null, ""), Profile.EMPTY)).isEqualTo(UNKNOWN);
        assertThat(verdict(session(later, null, null, "AWSの学習経験"), N2_4YEARS)).isEqualTo(CHECK);
        assertThat(verdict(session(later, 1, null, "AWSの学習経験"), N2_4YEARS)).isEqualTo(NG);
        assertThat(verdict(session(later, null, null, ""), Profile.EMPTY)).isEqualTo(OK);   // 条件がなければ誰でも
    }

    @Test
    @DisplayName("最初からチェックを入れるのは OK・CHECK・UNKNOWN（NG・終了・締切済みは入れない）")
    void preselect() {
        LocalDate later = LocalDate.of(2027, 1, 25);
        assertThat(SessionCheck.check(session(later, 2, null, ""), WEEK_BEFORE, N2_4YEARS, NOW).preselect()).isTrue();
        assertThat(SessionCheck.check(session(later, 1, null, ""), WEEK_BEFORE, N2_4YEARS, NOW).preselect()).isFalse();
        assertThat(SessionCheck.check(session(LocalDate.of(2026, 12, 7), null, null, ""), WEEK_BEFORE, N2_4YEARS, NOW).preselect()).isFalse();
        assertThat(SessionCheck.check(session(later, 2, null, ""), WEEK_BEFORE, Profile.EMPTY, NOW).preselect()).isTrue();
    }
}
