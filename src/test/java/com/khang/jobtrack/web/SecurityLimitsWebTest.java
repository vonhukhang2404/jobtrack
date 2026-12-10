package com.khang.jobtrack.web;

import com.khang.jobtrack.ai.AiException;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.mail.MailService;
import com.khang.jobtrack.service.AiUsageService;
import com.khang.jobtrack.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 送信回数の制限・AI 全体の上限・キャッシュのヘッダー */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SecurityLimitsWebTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    Clock clock;

    @Autowired
    UserService userService;

    @MockitoBean
    MailService mailService;

    @Test
    @DisplayName("同じ IP からパスワード再設定を 11 回送ると 429（メールを大量に送らせない）")
    void tooMany() throws Exception {
        for (int i = 0; i < 10; i++) {
            int s = mvc.perform(post("/password/forgot").with(csrf()).param("email", "nobody@example.com")
                    .with(r -> { r.setRemoteAddr("203.0.113.9"); return r; })).andReturn().getResponse().getStatus();
            assertThat(s).isNotEqualTo(429);
        }
        mvc.perform(post("/password/forgot").with(csrf()).param("email", "nobody@example.com")
                        .with(r -> { r.setRemoteAddr("203.0.113.9"); return r; }))
                .andExpect(status().is(429)).andExpect(header().exists("Retry-After"));
        // 別の IP は使える
        int other = mvc.perform(post("/password/forgot").with(csrf()).param("email", "nobody@example.com")
                .with(r -> { r.setRemoteAddr("203.0.113.10"); return r; })).andReturn().getResponse().getStatus();
        assertThat(other).isNotEqualTo(429);
    }

    @Test
    @DisplayName("AI：全員の合計が上限に達したら、まだ使っていない人も使えない")
    void globalLimit() {
        User demo = userService.findByEmail("demo@jobtrack.local");
        jdbc.update("DELETE FROM ai_usage WHERE usage_date = CURRENT_DATE");
        AiUsageService service = new AiUsageService(jdbc, clock, 30, 2);
        service.consume(demo);
        service.consume(demo);
        assertThatThrownBy(() -> service.consume(demo)).isInstanceOf(AiException.class)
                .extracting("code").isEqualTo("ai.error.globalLimit");
    }

    @Test
    @DisplayName("CSS・JS は中身のハッシュ付き URL で 1 年キャッシュ、画面の HTML は保存させない")
    void cacheHeaders() throws Exception {
        String html = mvc.perform(get("/login")).andReturn().getResponse().getContentAsString();
        String css = html.replaceAll("(?s).*href=\"(/css/jobtrack-[0-9a-f]{32}\\.css)\".*", "$1");
        assertThat(css).startsWith("/css/jobtrack-");
        mvc.perform(get(css)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=31536000, public, immutable"));
        mvc.perform(get("/login")).andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
        mvc.perform(get("/sw.js")).andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-cache")));
    }

    @Test
    @DisplayName("Bootstrap はアプリ内から配信（外部 CDN を使わない・CSP にも入れない）")
    void bootstrapSelfHosted() throws Exception {
        var res = mvc.perform(get("/login")).andReturn().getResponse();
        String html = res.getContentAsString();
        assertThat(html).doesNotContain("cdn.jsdelivr.net");
        assertThat(res.getHeader("Content-Security-Policy")).doesNotContain("cdn.jsdelivr.net");
        String bs = html.replaceAll("(?s).*href=\"(/css/bootstrap\\.min-[0-9a-f]{32}\\.css)\".*", "$1");
        assertThat(bs).startsWith("/css/bootstrap.min-");
        mvc.perform(get(bs)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=31536000, public, immutable"));
    }
}
