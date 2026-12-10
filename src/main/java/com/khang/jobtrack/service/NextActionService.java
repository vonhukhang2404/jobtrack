package com.khang.jobtrack.service;

import com.khang.jobtrack.entity.Interview;
import com.khang.jobtrack.entity.InterviewResult;
import com.khang.jobtrack.entity.Task;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.repository.InterviewRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * トップの「次にやること」：登録した予定から、今すぐやることを最大5つ選ぶ。
 *
 * 優先の順番（上ほど先）：
 *   1. 期限切れのタスク            … もう遅れているので一番先
 *   2. 3日以内の面接 → 面接の準備    … 想定質問の画面へ
 *   3. 3日以内のタスク
 *   4. 終わった面接で結果が未入力（30日以内）→ 結果を記録
 * 同じ順番の中では、日付が近いものが先。
 */
@Service
public class NextActionService {

    public static final int MAX = 5;
    static final int SOON_DAYS = 3;
    static final int RESULT_DAYS = 30;

    public enum Kind { OVERDUE, INTERVIEW, TASK, RESULT }

    /**
     * @param kind    種類（画面の文言・色）
     * @param title   タスク名、または面接の「何次」
     * @param company 企業名
     * @param date    日付
     * @param href    押したときの画面
     */
    public record NextAction(Kind kind, String title, String company, LocalDate date, String href) {
    }

    private final DashboardService dashboardService;
    private final InterviewRepository interviewRepository;

    public NextActionService(DashboardService dashboardService, InterviewRepository interviewRepository) {
        this.dashboardService = dashboardService;
        this.interviewRepository = interviewRepository;
    }

    public List<NextAction> find(User user, LocalDateTime now) {
        List<Task> tasks = dashboardService.findUpcomingTasks(user, now.toLocalDate());
        List<Interview> interviews = interviewRepository.findByApplicationCompanyUserIdOrderByScheduledAtDescIdDesc(user.getId());
        return pick(tasks, interviews, now);
    }

    /** 選ぶ部分（DB を使わないのでテストしやすい） */
    static List<NextAction> pick(List<Task> tasks, List<Interview> interviews, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        List<NextAction> list = new ArrayList<>();
        for (Task t : tasks) {
            if (t.isDone()) {
                continue;
            }
            String company = t.getApplication().getCompany().getName();
            String href = "/tasks/" + t.getId() + "/edit";
            if (t.getDueDate().isBefore(today)) {
                list.add(new NextAction(Kind.OVERDUE, t.getTitle(), company, t.getDueDate(), href));
            } else if (!t.getDueDate().isAfter(today.plusDays(SOON_DAYS))) {
                list.add(new NextAction(Kind.TASK, t.getTitle(), company, t.getDueDate(), href));
            }
        }
        for (Interview i : interviews) {
            LocalDate day = i.getScheduledAt().toLocalDate();
            String company = i.getApplication().getCompany().getName();
            String round = String.valueOf(i.getRound());
            if (!i.getScheduledAt().isBefore(now) && !day.isAfter(today.plusDays(SOON_DAYS))) {
                list.add(new NextAction(Kind.INTERVIEW, round, company, day,
                        "/applications/" + i.getApplication().getId() + "/ai-questions"));
            } else if (i.getScheduledAt().isBefore(now) && i.getResult() == InterviewResult.PENDING
                    && !day.isBefore(today.minusDays(RESULT_DAYS))) {
                list.add(new NextAction(Kind.RESULT, round, company, day, "/interviews/" + i.getId() + "/edit"));
            }
        }
        list.sort(Comparator.comparing(NextAction::kind).thenComparing(NextAction::date));
        return list.size() > MAX ? List.copyOf(list.subList(0, MAX)) : list;
    }
}
