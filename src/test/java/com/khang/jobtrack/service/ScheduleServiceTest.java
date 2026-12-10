package com.khang.jobtrack.service;

import com.khang.jobtrack.entity.Application;
import com.khang.jobtrack.entity.Company;
import com.khang.jobtrack.entity.Interview;
import com.khang.jobtrack.entity.InterviewResult;
import com.khang.jobtrack.entity.Task;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 「予定」：面接と締切を 1 つの一覧にまとめる */
class ScheduleServiceTest {

    static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 12, 0);

    static Application app(String company, String position) {
        Company c = new Company();
        c.setName(company);
        Application a = new Application();
        a.setCompany(c);
        a.setPosition(position);
        return a;
    }

    static Interview interview(Application a, LocalDateTime at) {
        Interview i = new Interview();
        i.setApplication(a);
        i.setRound(1);
        i.setScheduledAt(at);
        i.setResult(InterviewResult.PENDING);
        return i;
    }

    static Task task(Application a, String title, LocalDate due, boolean done) {
        Task t = new Task();
        t.setApplication(a);
        t.setTitle(title);
        t.setDueDate(due);
        t.setDone(done);
        return t;
    }

    @Test
    @DisplayName("これから＝これからの面接＋未完了の締切（期限切れが先頭）を近い順、終わったもの＝新しい順")
    void split() {
        Application a = app("さくらテック", "SE");
        Interview soon = interview(a, NOW.plusDays(2));
        Interview done = interview(a, NOW.minusDays(3));
        Task overdue = task(a, "ES", NOW.toLocalDate().minusDays(1), false);
        Task today = task(a, "SPI", NOW.toLocalDate(), false);
        Task finished = task(a, "説明会の返信", NOW.toLocalDate().minusDays(5), true);

        ScheduleService.Schedule s = ScheduleService.build(List.of(soon, done), List.of(overdue, today, finished), null, NOW);

        assertThat(s.upcoming()).extracting(ScheduleService.Item::title).containsExactly("ES", "SPI", "");
        assertThat(s.upcoming().get(0).overdue()).isTrue();
        assertThat(s.past()).hasSize(2);
        assertThat(s.past().get(0).interview()).isSameAs(done);   // 3日前 → 5日前 の順
        assertThat(s.total()).isEqualTo(5);
    }

    @Test
    @DisplayName("同じ日なら時刻順、締切（時刻なし）はその日の最後")
    void sameDay() {
        Application a = app("A社", "SE");
        Task t = task(a, "提出", NOW.toLocalDate().plusDays(1), false);
        Interview i = interview(a, NOW.plusDays(1).withHour(10));
        ScheduleService.Schedule s = ScheduleService.build(List.of(i), List.of(t), null, NOW);
        assertThat(s.upcoming()).extracting(ScheduleService.Item::type)
                .containsExactly(ScheduleService.Type.INTERVIEW, ScheduleService.Type.TASK);
    }

    @Test
    @DisplayName("検索：企業名・職種・内容（大文字小文字は区別しない）")
    void search() {
        Application a = app("Sakura Tech", "SE");
        Application b = app("ブルーウェーブ", "PG");
        ScheduleService.Schedule s = ScheduleService.build(List.of(interview(b, NOW.plusDays(1))),
                List.of(task(a, "ES提出", NOW.toLocalDate(), false)), "sakura", NOW);
        assertThat(s.upcoming()).hasSize(1);
        assertThat(s.upcoming().get(0).application()).isSameAs(a);
    }
}
