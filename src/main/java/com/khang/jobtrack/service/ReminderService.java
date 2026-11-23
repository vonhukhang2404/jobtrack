package com.khang.jobtrack.service;

import com.khang.jobtrack.common.Messages;
import com.khang.jobtrack.config.AppProperties;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.mail.MailException;
import com.khang.jobtrack.mail.MailService;
import com.khang.jobtrack.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * 毎朝のリマインドメール：期限切れ・今日・明日のタスクと、今日・明日の面接。
 * 何もない人には送らない。設定画面でオフにできる。
 */
@Service
public class ReminderService {

    private static final Logger log = LoggerFactory.getLogger(ReminderService.class);
    /** Brevo の無料枠は 1日 300 通。確認メールなどの分を残しておく */
    static final int MAX_MAILS_PER_RUN = 200;

    private final UserRepository userRepository;
    private final JdbcTemplate jdbc;
    private final MailService mailService;
    private final Messages messages;
    private final AppProperties appProperties;
    private final Clock clock;

    public ReminderService(UserRepository userRepository, JdbcTemplate jdbc, MailService mailService,
                           Messages messages, AppProperties appProperties, Clock clock) {
        this.userRepository = userRepository;
        this.jdbc = jdbc;
        this.mailService = mailService;
        this.messages = messages;
        this.appProperties = appProperties;
        this.clock = clock;
    }

    record TaskItem(String title, LocalDate dueDate, String company) {}

    record InterviewItem(LocalDateTime at, int round, String company) {}

    /** @return 送ったメールの数 */
    public int sendDailyReminders() {
        LocalDate today = LocalDate.now(clock);
        int sent = 0;
        for (User user : userRepository.findByEmailVerifiedTrueAndReminderEnabledTrue()) {
            if (sent >= MAX_MAILS_PER_RUN) {
                log.warn("リマインド：1回の上限 {} 通に達したので、残りは送りません", MAX_MAILS_PER_RUN);
                break;
            }
            if (appProperties.isDemo(user.getEmail())) {
                continue;
            }
            List<TaskItem> tasks = tasksDue(user.getId(), today);
            List<InterviewItem> interviews = interviewsSoon(user.getId(), today);
            if (tasks.isEmpty() && interviews.isEmpty()) {
                continue;
            }
            try {
                Locale locale = Locale.forLanguageTag(user.getLocale());
                mailService.send(user.getEmail(), user.getName(),
                        messages.getIn(locale, "mail.reminder.subject", tasks.size() + interviews.size()),
                        buildBody(user, locale, today, tasks, interviews));
                sent++;
            } catch (MailException e) {
                log.warn("リマインド：1件送れませんでした");
            }
        }
        return sent;
    }

    String buildBody(User user, Locale locale, LocalDate today, List<TaskItem> tasks, List<InterviewItem> interviews) {
        DateTimeFormatter date = DateTimeFormatter.ofPattern(messages.getIn(locale, "fmt.date"));
        DateTimeFormatter dateTime = DateTimeFormatter.ofPattern(messages.getIn(locale, "fmt.dateTime"));
        StringBuilder sb = new StringBuilder();
        sb.append(messages.getIn(locale, "mail.reminder.greeting", user.getName())).append("\n\n");
        if (!interviews.isEmpty()) {
            sb.append(messages.getIn(locale, "mail.reminder.interviews")).append('\n');
            for (InterviewItem i : interviews) {
                sb.append("・").append(i.at().format(dateTime)).append("  ").append(i.company())
                        .append(" ").append(messages.getIn(locale, "interview.round", i.round())).append('\n');
            }
            sb.append('\n');
        }
        if (!tasks.isEmpty()) {
            sb.append(messages.getIn(locale, "mail.reminder.tasks")).append('\n');
            for (TaskItem t : tasks) {
                String mark = t.dueDate().isBefore(today) ? messages.getIn(locale, "mail.reminder.overdue") + " " : "";
                sb.append("・").append(mark).append(t.dueDate().format(date)).append("  ")
                        .append(t.title()).append(" — ").append(t.company()).append('\n');
            }
            sb.append('\n');
        }
        String base = appProperties.baseUrl();
        if (!base.isEmpty()) {
            sb.append(base).append("/\n\n");
            sb.append(messages.getIn(locale, "mail.reminder.footer", base + "/settings")).append('\n');
        }
        return sb.toString();
    }

    private List<TaskItem> tasksDue(long userId, LocalDate today) {
        return jdbc.query("""
                SELECT t.title, t.due_date, c.name
                FROM tasks t JOIN applications a ON a.id = t.application_id JOIN companies c ON c.id = a.company_id
                WHERE c.user_id = ? AND t.done = FALSE AND t.due_date <= ?
                ORDER BY t.due_date, t.id LIMIT 20
                """, (rs, n) -> new TaskItem(rs.getString(1), rs.getDate(2).toLocalDate(), rs.getString(3)),
                userId, today.plusDays(1));
    }

    private List<InterviewItem> interviewsSoon(long userId, LocalDate today) {
        return jdbc.query("""
                SELECT i.scheduled_at, i.round, c.name
                FROM interviews i JOIN applications a ON a.id = i.application_id JOIN companies c ON c.id = a.company_id
                WHERE c.user_id = ? AND i.scheduled_at >= ? AND i.scheduled_at < ?
                ORDER BY i.scheduled_at LIMIT 20
                """, (rs, n) -> new InterviewItem(rs.getTimestamp(1).toLocalDateTime(), rs.getInt(2), rs.getString(3)),
                userId, Timestamp.valueOf(today.atStartOfDay()), Timestamp.valueOf(today.plusDays(2).atStartOfDay()));
    }
}
