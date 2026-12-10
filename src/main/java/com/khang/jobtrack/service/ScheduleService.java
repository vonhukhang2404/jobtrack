package com.khang.jobtrack.service;

import com.khang.jobtrack.common.TextSearch;
import com.khang.jobtrack.entity.Application;
import com.khang.jobtrack.entity.Interview;
import com.khang.jobtrack.entity.Task;
import com.khang.jobtrack.entity.User;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 「予定」画面：面接と締切（タスク）を、1 つの一覧にまとめる。
 *  - これから：これからの面接 ＋ まだ終わっていない締切（期限切れも含む）… 近い順
 *  - 終わったもの：終わった面接 ＋ 完了した締切 … 新しい順
 */
@Service
public class ScheduleService {

    public enum Type { INTERVIEW, TASK }

    /**
     * 一覧の 1 行
     *
     * @param time    時刻（締切は null）
     * @param title   締切の名前（面接は空。画面で「○次面接」と出す）
     * @param overdue 期限切れの締切
     */
    public record Item(Type type, Long id, LocalDate date, LocalTime time, String title, int round,
                       Application application, boolean done, boolean overdue, Interview interview, Task task) {

        public LocalDateTime sortKey() {
            return date.atTime(time == null ? LocalTime.MAX : time);
        }
    }

    public record Schedule(List<Item> upcoming, List<Item> past, int total) {
    }

    private final InterviewService interviewService;
    private final TaskService taskService;

    public ScheduleService(InterviewService interviewService, TaskService taskService) {
        this.interviewService = interviewService;
        this.taskService = taskService;
    }

    public Schedule find(User user, String q, LocalDateTime now) {
        return build(interviewService.findAllByUser(user), taskService.findAllByUser(user), q, now);
    }

    /** まとめる部分（DB を使わないのでテストしやすい） */
    static Schedule build(List<Interview> interviews, List<Task> tasks, String q, LocalDateTime now) {
        List<Item> upcoming = new ArrayList<>();
        List<Item> past = new ArrayList<>();
        for (Interview i : interviews) {
            Application a = i.getApplication();
            if (!TextSearch.matches(q, a.getCompany().getName(), a.getPosition(), i.getNotes())) {
                continue;
            }
            boolean isPast = i.getScheduledAt().isBefore(now);
            Item item = new Item(Type.INTERVIEW, i.getId(), i.getScheduledAt().toLocalDate(), i.getScheduledAt().toLocalTime(),
                    "", i.getRound(), a, isPast, false, i, null);
            (isPast ? past : upcoming).add(item);
        }
        for (Task t : tasks) {
            Application a = t.getApplication();
            if (!TextSearch.matches(q, t.getTitle(), a.getCompany().getName(), a.getPosition())) {
                continue;
            }
            boolean overdue = !t.isDone() && t.getDueDate().isBefore(now.toLocalDate());
            Item item = new Item(Type.TASK, t.getId(), t.getDueDate(), null, t.getTitle(), 0, a, t.isDone(), overdue, null, t);
            (t.isDone() ? past : upcoming).add(item);
        }
        upcoming.sort(Comparator.comparing(Item::sortKey));
        past.sort(Comparator.comparing(Item::sortKey).reversed());
        return new Schedule(upcoming, past, interviews.size() + tasks.size());
    }
}
