package com.khang.jobtrack.web;

import com.khang.jobtrack.mail.MailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * おかしな入力（長すぎる・ありえない日付・NUL 文字など）で 500 エラーにならず、
 * 入力欄の下にエラーが出ることを確認する。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InputValidationWebTest {

    static final String DEMO = "demo@jobtrack.local";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    MailService mailService;

    long companyId;
    long applicationId;

    @BeforeEach
    void ids() {
        companyId = jdbc.queryForObject(
                "SELECT min(c.id) FROM companies c JOIN users u ON u.id = c.user_id WHERE u.email = ?", Long.class, DEMO);
        applicationId = jdbc.queryForObject(
                "SELECT min(a.id) FROM applications a WHERE a.company_id = ?", Long.class, companyId);
    }

    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder req) {
        return req.with(csrf()).with(user(DEMO));
    }

    @Test
    @DisplayName("メモは 2000 文字まで")
    void companyMemoTooLong() throws Exception {
        mvc.perform(as(post("/companies")).param("name", "長いメモ株式会社").param("memo", "a".repeat(2001)))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("companyForm", "memo"));
    }

    @Test
    @DisplayName("NUL 文字は取り除いて保存する（DB エラーにしない）")
    void nulCharIsRemoved() throws Exception {
        mvc.perform(as(post("/companies")).param("name", "ヌル\u0000テスト株式会社"))
                .andExpect(status().is3xxRedirection());
        Integer count = jdbc.queryForObject("SELECT count(*) FROM companies WHERE name = 'ヌルテスト株式会社'", Integer.class);
        assertThat(count).isEqualTo(1);
    }

    @Test
    @DisplayName("求人票は 20000 文字まで、日付は 2000〜2100 年")
    void applicationLimits() throws Exception {
        mvc.perform(as(post("/applications")).param("companyId", String.valueOf(companyId)).param("position", "Java")
                        .param("status", "ENTRY").param("appliedAt", "0001-01-01").param("jdText", "a".repeat(20001)))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("applicationForm", "appliedAt", "jdText"));
    }

    @Test
    @DisplayName("何次面接かは 1〜20")
    void interviewRoundMax() throws Exception {
        mvc.perform(as(post("/interviews")).param("applicationId", String.valueOf(applicationId)).param("round", "2147483647")
                        .param("scheduledAt", "2026-12-20T10:00").param("format", "ONLINE").param("result", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("interviewForm", "round"));
    }

    @Test
    @DisplayName("シフトは 24 時間まで")
    void shiftTooLong() throws Exception {
        mvc.perform(as(post("/shifts")).param("workplace", "ローソン")
                        .param("startAt", "2026-12-21T09:00").param("endAt", "2026-12-24T09:00"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("shiftForm", "endAt"));
    }

    @Test
    @DisplayName("全角のパスワードで 72 バイトを超えると、500 ではなく入力エラー")
    void passwordOver72Bytes() throws Exception {
        String pw = "あ".repeat(30); // 90 バイト
        mvc.perform(post("/register").with(csrf()).param("name", "テスト").param("email", "bytes@example.com")
                        .param("password", pw).param("confirmPassword", pw))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("registerForm", "password"));
    }

    @Test
    @DisplayName("パスワードが空欄のとき、エラー文は 1 回だけ")
    void emptyPasswordSingleError() throws Exception {
        String html = mvc.perform(post("/register").with(csrf()).param("name", "テスト").param("email", "empty@example.com")
                        .param("password", "").param("confirmPassword", ""))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        int first = html.indexOf("パスワードは8文字以上");
        assertThat(first).isPositive();
        assertThat(html.indexOf("パスワードは8文字以上", first + 1)).isEqualTo(-1);
    }

    @Test
    @DisplayName("ありえない番号の一覧項目は 400（500 にしない）")
    void hugeListIndexIsBadRequest() throws Exception {
        mvc.perform(as(post("/applications/" + applicationId + "/ai-tasks"))
                        .param("items[999999].selected", "true").param("items[999999].title", "x"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("URL の id が数字でなければ 400")
    void badPathIdIsBadRequest() throws Exception {
        mvc.perform(as(get("/companies/abc/edit"))).andExpect(status().isBadRequest());
    }
}
