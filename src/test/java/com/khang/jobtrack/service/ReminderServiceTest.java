package com.khang.jobtrack.service;

import com.khang.jobtrack.common.Messages;
import com.khang.jobtrack.config.AppProperties;
import com.khang.jobtrack.entity.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/** 毎朝のリマインドメールの本文 */
class ReminderServiceTest {

    @Test
    @DisplayName("面接・タスク（期限切れの印）・設定画面へのリンクが入る。本人の言語で書く")
    void buildsBodyInUserLanguage() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasename("messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        ReminderService service = new ReminderService(null, null, null, new Messages(source),
                new AppProperties("https://jobtrack.example", "demo@jobtrack.local"), null);
        User user = new User();
        user.setName("Khang");
        LocalDate today = LocalDate.of(2026, 11, 23);

        String body = service.buildBody(user, Locale.ENGLISH, today,
                List.of(new ReminderService.TaskItem("Submit ES", today.minusDays(1), "Sakura"),
                        new ReminderService.TaskItem("SPI test", today, "Naniwa")),
                List.of(new ReminderService.InterviewItem(today.plusDays(1).atTime(10, 0), 2, "Sakura")));

        assertThat(body).startsWith("Good morning, Khang.")
                .contains("■ Interviews", "Sakura", "■ Tasks", "[Overdue] ", "Submit ES — Sakura")
                .contains("https://jobtrack.example/settings");
        assertThat(body.indexOf("[Overdue]")).isLessThan(body.indexOf("Submit ES"));
        assertThat(body).doesNotContain("[Overdue] 2026/11/23");   // 今日のタスクは期限切れではない
    }
}
