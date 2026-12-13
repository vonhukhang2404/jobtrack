package com.khang.jobtrack.web;

import com.khang.jobtrack.mail.MailService;
import com.khang.jobtrack.service.DemoDataService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/** 「デモのデータを元に戻す」：お試し用アカウントだけ・AI の回数はそのまま・続けては押せない */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DemoResetWebTest {

    static final String DEMO = "demo@jobtrack.local";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    MailService mailService;

    @Autowired
    DemoDataService demoDataService;

    private int demoCompanies() {
        return jdbc.queryForObject("SELECT count(*) FROM companies c JOIN users u ON u.id = c.user_id WHERE u.email = ?",
                Integer.class, DEMO);
    }

    @Test
    @DisplayName("消されたデータが戻り、AI の利用回数は残る。1 分以内の 2 回目は断る。ほかの人は使えない")
    void resetDemo() throws Exception {
        demoDataService.reset();             // ほかのテストや手動の操作に左右されないように、まず最初の状態にする
        int before = demoCompanies();
        jdbc.update("DELETE FROM companies WHERE user_id = (SELECT id FROM users WHERE email = ?)", DEMO);
        jdbc.update("INSERT INTO ai_usage (user_id, usage_date, count) SELECT id, CURRENT_DATE, 7 FROM users WHERE email = ? "
                + "ON CONFLICT (user_id, usage_date) DO UPDATE SET count = 7", DEMO);
        assertThat(demoCompanies()).isZero();

        mvc.perform(post("/settings/demo-reset").with(csrf()).with(user(DEMO))).andExpect(redirectedUrl("/"));
        assertThat(demoCompanies()).isEqualTo(before);
        assertThat(jdbc.queryForObject("SELECT count FROM ai_usage a JOIN users u ON u.id = a.user_id "
                + "WHERE u.email = ? AND a.usage_date = CURRENT_DATE", Integer.class, DEMO)).isEqualTo(7);

        // すぐにもう一度 → 断る
        mvc.perform(post("/settings/demo-reset").with(csrf()).with(user(DEMO))).andExpect(redirectedUrl("/settings"));

        // お試し用ではないアカウント → 何もしない
        mvc.perform(post("/settings/demo-reset").with(csrf()).with(user("newbie@example.com"))).andExpect(redirectedUrl("/settings"));
    }

    @Test
    @DisplayName("「空にする」：お試し用アカウントのデータだけ消える。ほかの人は使えない。「元に戻す」で戻る")
    void clearDemo() throws Exception {
        demoDataService.reset();
        int before = demoCompanies();
        assertThat(before).isPositive();
        int others = jdbc.queryForObject("SELECT count(*) FROM companies c JOIN users u ON u.id = c.user_id WHERE u.email <> ?",
                Integer.class, DEMO);

        // お試し用ではないアカウント → 何もしない
        mvc.perform(post("/settings/demo-clear").with(csrf()).with(user("newbie@example.com"))).andExpect(redirectedUrl("/settings"));
        assertThat(demoCompanies()).isEqualTo(before);

        mvc.perform(post("/settings/demo-clear").with(csrf()).with(user(DEMO))).andExpect(redirectedUrl("/inbox"));
        assertThat(demoCompanies()).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM companies c JOIN users u ON u.id = c.user_id WHERE u.email <> ?",
                Integer.class, DEMO)).isEqualTo(others);

        demoDataService.reset();
        assertThat(demoCompanies()).isEqualTo(before);
    }
}
