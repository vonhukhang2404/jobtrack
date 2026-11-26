package com.khang.jobtrack.service;

import com.khang.jobtrack.entity.User;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 「はじめの一歩」：初めての人が、どの順番で何をすればよいかを示す。
 * 本人のデータを見て、終わった手順にチェックを付け、次にやることを 1 つ示す。
 */
@Service
public class OnboardingService {

    /** 手順（key は画面の文言、href はその手順の画面） */
    public record Step(String key, String icon, String href, boolean done) {}

    public record Progress(List<Step> steps, int doneCount, Step next) {
        public boolean isComplete() {
            return next == null;
        }

        public int percent() {
            return steps.isEmpty() ? 100 : doneCount * 100 / steps.size();
        }
    }

    private final JdbcTemplate jdbc;

    public OnboardingService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Progress progress(User user) {
        Boolean[] d = jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM companies c WHERE c.user_id = ?),
                       EXISTS (SELECT 1 FROM applications a JOIN companies c ON c.id = a.company_id WHERE c.user_id = ?),
                       EXISTS (SELECT 1 FROM applications a JOIN companies c ON c.id = a.company_id
                               WHERE c.user_id = ? AND a.jd_text IS NOT NULL AND a.jd_text <> ''),
                       EXISTS (SELECT 1 FROM ai_results r JOIN applications a ON a.id = r.application_id
                               JOIN companies c ON c.id = a.company_id WHERE c.user_id = ?),
                       EXISTS (SELECT 1 FROM interviews i JOIN applications a ON a.id = i.application_id
                               JOIN companies c ON c.id = a.company_id WHERE c.user_id = ?)
                       OR EXISTS (SELECT 1 FROM tasks t JOIN applications a ON a.id = t.application_id
                               JOIN companies c ON c.id = a.company_id WHERE c.user_id = ?),
                       EXISTS (SELECT 1 FROM part_time_shifts s WHERE s.user_id = ?)
                """, (rs, n) -> new Boolean[]{rs.getBoolean(1), rs.getBoolean(2), rs.getBoolean(3),
                        rs.getBoolean(4), rs.getBoolean(5), rs.getBoolean(6)},
                user.getId(), user.getId(), user.getId(), user.getId(), user.getId(), user.getId(), user.getId());
        return build(d);
    }

    static Progress build(Boolean[] d) {
        List<Step> steps = List.of(
                new Step("company", "company", "/companies/new", d[0]),
                new Step("application", "application", "/applications/new", d[1]),
                new Step("jd", "book", "/applications", d[2]),
                new Step("ai", "ai", "/applications", d[3]),
                new Step("schedule", "interview", "/interviews/new", d[4]),
                new Step("shift", "shift", "/shifts/new", d[5]));
        int done = (int) steps.stream().filter(Step::done).count();
        Step next = steps.stream().filter(s -> !s.done()).findFirst().orElse(null);
        return new Progress(steps, done, next);
    }
}
