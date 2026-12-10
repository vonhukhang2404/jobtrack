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
import java.util.ArrayList;
import java.util.List;

import static com.khang.jobtrack.service.NextActionService.Kind.*;
import static org.assertj.core.api.Assertions.assertThat;

/** トップの「次にやること」の選び方と順番 */
class NextActionServiceTest {

    static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 12, 0);
    static final LocalDate TODAY = NOW.toLocalDate();
    static final Application APP = app();

    static Application app() {
        Company c = new Company();
        c.setName("さくらテック");
        Application a = new Application();
        a.setCompany(c);
        return a;
    }

    static Task task(String title, LocalDate due, boolean done) {
        Task t = new Task();
        t.setApplication(APP);
        t.setTitle(title);
        t.setDueDate(due);
        t.setDone(done);
        return t;
    }

    static Interview interview(int round, LocalDateTime at, InterviewResult result) {
        Interview i = new Interview();
        i.setApplication(APP);
        i.setRound(round);
        i.setScheduledAt(at);
        i.setResult(result);
        return i;
    }

    @Test
    @DisplayName("期限切れ → 面接の準備 → もうすぐのタスク → 結果の記録 の順。同じ種類は日付の近い順")
    void order() {
        List<NextActionService.NextAction> list = NextActionService.pick(
                List.of(task("ES", TODAY.plusDays(2), false), task("SPI", TODAY.minusDays(1), false),
                        task("説明会", TODAY, false)),
                List.of(interview(2, NOW.plusDays(3), InterviewResult.PENDING),
                        interview(1, NOW.minusDays(2), InterviewResult.PENDING)),
                NOW);
        assertThat(list).extracting(NextActionService.NextAction::kind)
                .containsExactly(OVERDUE, INTERVIEW, TASK, TASK, RESULT);
        assertThat(list).extracting(NextActionService.NextAction::title)
                .containsExactly("SPI", "2", "説明会", "ES", "1");
    }

    @Test
    @DisplayName("入れないもの：完了したタスク、4日以上先、結果が入った面接、30日より前の面接")
    void excluded() {
        List<NextActionService.NextAction> list = NextActionService.pick(
                List.of(task("done", TODAY, true), task("later", TODAY.plusDays(4), false)),
                List.of(interview(1, NOW.plusDays(5), InterviewResult.PENDING),
                        interview(2, NOW.minusDays(3), InterviewResult.PASSED),
                        interview(3, NOW.minusDays(31), InterviewResult.PENDING)),
                NOW);
        assertThat(list).isEmpty();
    }

    @Test
    @DisplayName("多くても5つまで")
    void max() {
        List<Task> tasks = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            tasks.add(task("t" + i, TODAY.minusDays(i), false));
        }
        assertThat(NextActionService.pick(tasks, List.of(), NOW)).hasSize(NextActionService.MAX);
    }
}
