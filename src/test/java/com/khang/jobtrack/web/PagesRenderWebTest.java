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
    @DisplayName("ログイン後の全画面が ja / en / vi で 200")
    void allPagesRender() throws Exception {
        long cid = jdbc.queryForObject("SELECT min(c.id) FROM companies c JOIN users u ON u.id = c.user_id WHERE u.email = ?", Long.class, DEMO);
        long aid = jdbc.queryForObject("SELECT min(a.id) FROM applications a WHERE a.company_id IN "
                + "(SELECT c.id FROM companies c JOIN users u ON u.id = c.user_id WHERE u.email = ?)", Long.class, DEMO);
        List<String> pages = List.of("/", "/companies", "/companies/new", "/companies/" + cid + "/edit",
                "/applications", "/applications/new", "/applications/" + aid, "/applications/" + aid + "/edit",
                "/applications/" + aid + "/ai-summary", "/applications/" + aid + "/ai-tasks",
                "/applications/" + aid + "/ai-questions", "/applications/" + aid + "/ai-reverse",
                "/interviews", "/interviews/new", "/tasks", "/tasks/new", "/shifts", "/shifts/new",
                "/imports", "/settings", "/guide", "/calendar.ics");
        List<String> failed = new ArrayList<>();
        for (String lang : List.of("ja", "en", "vi")) {
            for (String page : pages) {
                int status = mvc.perform(get(page).param("lang", lang).with(user(DEMO)))
                        .andReturn().getResponse().getStatus();
                if (status != 200) {
                    failed.add(lang + " " + page + " → " + status);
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
