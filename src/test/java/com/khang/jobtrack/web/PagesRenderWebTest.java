package com.khang.jobtrack.web;

import com.khang.jobtrack.mail.MailService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * すべての画面が、3 つの言語でエラーなく表示できること（テンプレートの書き間違いを早く見つける）。
 * 例：Thymeleaf 3.1 では th:href の中で @bean を呼ぶと、画面を開いたときに初めてエラーになる。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PagesRenderWebTest {

    static final String DEMO = "demo@jobtrack.local";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    MailService mailService;

    @Test
    @DisplayName("ログイン後の全画面が ja / en / vi で 200、足りない文言（??key??）がない")
    void allPagesRender() throws Exception {
        long iid = jdbc.queryForObject("SELECT min(i.id) FROM interviews i JOIN applications a ON a.id = i.application_id "
                + "JOIN companies c ON c.id = a.company_id JOIN users u ON u.id = c.user_id WHERE u.email = ?", Long.class, DEMO);
        long tid = jdbc.queryForObject("SELECT min(t.id) FROM tasks t JOIN applications a ON a.id = t.application_id "
                + "JOIN companies c ON c.id = a.company_id JOIN users u ON u.id = c.user_id WHERE u.email = ?", Long.class, DEMO);
        List<String> pages = List.of("/", "/schedule", "/interviews/new", "/interviews/" + iid + "/edit",
                "/tasks/new", "/tasks/" + tid + "/edit", "/inbox", "/keigo", "/settings", "/guide",
                "/calendar.ics", "/schedule.csv");
        List<String> failed = new ArrayList<>();
        for (String lang : List.of("ja", "en", "vi")) {
            for (String page : pages) {
                var res = mvc.perform(get(page).param("lang", lang).with(user(DEMO))).andReturn().getResponse();
                if (res.getStatus() != 200) {
                    failed.add(lang + " " + page + " → " + res.getStatus());
                }
                // 消したメッセージのキーを、まだ画面で使っていると「??key_ja??」と出る
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\?\\?[a-zA-Z0-9_.]+\\?\\?")
                        .matcher(res.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
                if (m.find()) {
                    failed.add(lang + " " + page + " → " + m.group());
                }
            }
        }
        assertThat(failed).isEmpty();
    }

    @Test
    @DisplayName("ログイン前の画面も 200")
    void publicPagesRender() throws Exception {
        List<String> failed = new ArrayList<>();
        for (String page : List.of("/login", "/register", "/password/forgot", "/guide", "/offline.html", "/manifest.webmanifest", "/sw.js")) {
            int status = mvc.perform(get(page)).andReturn().getResponse().getStatus();
            if (status != 200) {
                failed.add(page + " → " + status);
            }
        }
        assertThat(failed).isEmpty();
    }
}
