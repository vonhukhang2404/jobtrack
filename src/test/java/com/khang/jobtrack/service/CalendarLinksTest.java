package com.khang.jobtrack.service;

import com.khang.jobtrack.config.AppProperties;
import com.khang.jobtrack.entity.Application;
import com.khang.jobtrack.entity.Company;
import com.khang.jobtrack.entity.Interview;
import com.khang.jobtrack.entity.Task;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** 「Googleカレンダーに追加」のリンク：日時の形・文字の変換・長さの制限 */
class CalendarLinksTest {

    private final CalendarLinks links = new CalendarLinks(new AppProperties("https://jt.example.com/", "demo@jobtrack.local"));

    private Application application() {
        Company c = new Company();
        c.setName("ミナト ソフト&Co.");
        Application a = new Application();
        a.setCompany(c);
        a.setPosition("Java エンジニア");
        ReflectionTestUtils.setField(a, "id", 42L);
        return a;
    }

    /** URL の ?a=b&c=d を、元の文字に戻して取り出す */
    private static Map<String, String> params(String url) {
        return Arrays.stream(URI.create(url).getRawQuery().split("&"))
                .map(kv -> kv.split("=", 2))
                .collect(Collectors.toMap(kv -> kv[0], kv -> URLDecoder.decode(kv[1], StandardCharsets.UTF_8)));
    }

    @Test
    @DisplayName("面接は開始から 1 時間、東京の時間で作る")
    void interview() {
        Interview i = new Interview();
        i.setApplication(application());
        i.setRound(2);
        i.setScheduledAt(LocalDateTime.of(2026, 12, 20, 9, 30));
        i.setNotes("持ち物：履歴書");

        String url = links.interview(i);
        Map<String, String> p = params(url);

        assertThat(url).startsWith("https://calendar.google.com/calendar/render?action=TEMPLATE");
        assertThat(url).doesNotContain(" ").doesNotContain("+");
        assertThat(p.get("dates")).isEqualTo("20261220T093000/20261220T103000");
        assertThat(p.get("ctz")).isEqualTo("Asia/Tokyo");
        assertThat(p.get("text")).isEqualTo("【面接2次】ミナト ソフト&Co.");
        assertThat(p.get("details")).contains("持ち物：履歴書").contains("https://jt.example.com/applications/42");
    }

    @Test
    @DisplayName("タスクは期限日の終日予定（終わりは翌日）")
    void taskAllDay() {
        Task t = new Task();
        t.setApplication(application());
        t.setTitle("ES提出");
        t.setDueDate(LocalDate.of(2026, 12, 31));

        Map<String, String> p = params(links.task(t));
        assertThat(p.get("dates")).isEqualTo("20261231/20270101");
        assertThat(p.get("text")).isEqualTo("【期限】ES提出（ミナト ソフト&Co.）");
    }

    @Test
    @DisplayName("説明が長すぎるときは切って、URL が長くなりすぎないようにする")
    void longDetailsAreCut() {
        Interview i = new Interview();
        i.setApplication(application());
        i.setRound(1);
        i.setScheduledAt(LocalDateTime.of(2026, 12, 20, 9, 30));
        i.setNotes("あ".repeat(2000));

        assertThat(params(links.interview(i)).get("details")).hasSizeLessThanOrEqualTo(801).endsWith("…");
    }
}
