package com.khang.jobtrack.web;

import com.khang.jobtrack.ai.AiClient;
import com.khang.jobtrack.mail.MailService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * メールを読む → 登録 → 返信 の流れを、画面を通して確かめる（AI は偽物）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InboxWebTest {

    static final String DEMO = "demo@jobtrack.local";
    static final String COMPANY = "テスト受信箱株式会社";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    AiClient aiClient;

    @MockitoBean
    MailService mailService;

    MockHttpSession session = new MockHttpSession();
    Cookie[] cookies = new Cookie[0];
    String day;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM ai_usage WHERE user_id = (SELECT id FROM users WHERE email = ?)", DEMO);
        day = LocalDate.now().plusDays(7).toString();
        when(aiClient.generateJson(anyString())).thenAnswer(inv -> {
            String prompt = inv.getArgument(0);
            if (prompt.contains("返信するメール")) {
                return "{\"subject\":\"Re: 面接\",\"body\":\"お世話になっております。\",\"points\":[]}";
            }
            if (prompt.contains("学内説明会テスト")) {
                java.time.LocalDate past = LocalDate.now().minusDays(3);
                java.time.LocalDate later = LocalDate.now().plusDays(20);
                return """
                        {"kind":"SESSION_LIST","summaryEasy":"説明会の一覧です","sessions":[
                          {"company":"終わった社","month":%d,"day":%d,"time":"11:00","format":"ONLINE","jlpt":2},
                          {"company":"テスト説明会株式会社","month":%d,"day":%d,"time":"15:30","format":"ONLINE","jlpt":2}],
                         "apply":{"email":"career@school.example.jp","daysBefore":7,"time":"15:30","howTo":"メールで"}}
                        """.formatted(past.getMonthValue(), past.getDayOfMonth(), later.getMonthValue(), later.getDayOfMonth());
            }
            if (prompt.contains("日付が過ぎた案内")) {
                return """
                        {"kind":"INFO_SESSION","company":"過去社","summaryEasy":"説明会です","events":[
                          {"type":"EVENT","title":"会社説明会","date":"%s","time":"17:30","format":"ONLINE"}]}
                        """.formatted(LocalDate.now().minusDays(20));
            }
            if (prompt.contains("終わった説明会だけ")) {
                LocalDate past = LocalDate.now().minusDays(3);
                return """
                        {"kind":"SESSION_LIST","summaryEasy":"好きな日を選んで申し込んでください","sessions":[
                          {"company":"終わった社","month":%d,"day":%d,"time":"11:00","format":"ONLINE"}]}
                        """.formatted(past.getMonthValue(), past.getDayOfMonth());
            }
            if (prompt.contains("キャリアマップ")) {
                return "{\"kind\":\"NOTICE\",\"company\":\"\",\"summaryEasy\":\"学校から新しいメッセージが届きました\",\"todo\":[\"サイトにログインして読む\"],\"events\":[],\"reply\":false,\"noReply\":true}";
            }
            if (prompt.contains("日本語の先生")) {
                return "{\"corrected\":\"山田様\",\"comment\":\"OK\",\"changes\":[{\"before\":\"山田さん\",\"after\":\"山田様\",\"why\":\"様\"}]}";
            }
            return """
                    {"kind":"INTERVIEW","company":"%s","position":"SE","summaryEasy":"一次面接の案内です",
                     "todo":["履歴書"],"events":[
                       {"type":"INTERVIEW","title":"一次面接","date":"%s","time":"10:30","round":1,"format":"OFFLINE"},
                       {"type":"DEADLINE","title":"日程の返信","date":"%s","time":"","round":1,"format":""}],
                     "status":"FIRST_INTERVIEW","reply":true,"replyBy":"%s","words":[]}
                    """.formatted(COMPANY, day, day, day);
        });
    }

    /** 同じログイン（セッション）で続けて送る */
    MvcResult send(MockHttpServletRequestBuilder req) throws Exception {
        req.with(user(DEMO)).with(csrf()).session(session);
        if (cookies.length > 0) {
            req.cookie(cookies);
        }
        MvcResult r = mvc.perform(req).andReturn();
        if (r.getRequest().getSession(false) instanceof MockHttpSession s) {
            session = s;
        }
        if (r.getResponse().getCookies().length > 0) {
            cookies = r.getResponse().getCookies();
        }
        return r;
    }

    long count(String sql) {
        return jdbc.queryForObject(sql, Long.class, COMPANY);
    }

    @Test
    @DisplayName("貼る → 結果 → 登録（2回押しても二重にならない）→ 返信")
    void flow() throws Exception {
        MvcResult r = send(post("/inbox").param("text", "一次面接のご案内"));
        assertThat(r.getResponse().getRedirectedUrl()).isEqualTo("/inbox/result");

        String html = send(get("/inbox/result")).getResponse().getContentAsString();
        assertThat(html).contains("一次面接の案内です").contains(COMPANY).contains("value=\"" + day + "\"");
        // 開いた <details> にも summary がある（無いとブラウザが英語の「Details」を表示する）
        assertThat(html).containsPattern("<details open=\"open\">\\s*<summary class=\"small mb-2 d-none\"");

        for (int i = 0; i < 2; i++) {
            r = send(post("/inbox/save").param("company", COMPANY).param("position", "SE")
                    .param("updateStatus", "true").param("status", "FIRST_INTERVIEW")
                    .param("items[0].selected", "true").param("items[0].type", "INTERVIEW").param("items[0].title", "一次面接")
                    .param("items[0].date", day).param("items[0].time", "10:30").param("items[0].round", "1").param("items[0].format", "OFFLINE")
                    .param("items[1].selected", "true").param("items[1].type", "DEADLINE").param("items[1].title", "日程の返信")
                    .param("items[1].date", day).param("items[1].round", "1").param("items[1].format", ""));
            assertThat(r.getResponse().getRedirectedUrl()).isEqualTo("/inbox/result");
        }
        assertThat(count("SELECT count(*) FROM companies WHERE name = ?")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM applications a JOIN companies c ON c.id = a.company_id WHERE c.name = ?")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM interviews i JOIN applications a ON a.id = i.application_id JOIN companies c ON c.id = a.company_id WHERE c.name = ?")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM tasks t JOIN applications a ON a.id = t.application_id JOIN companies c ON c.id = a.company_id WHERE c.name = ?")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT a.status FROM applications a JOIN companies c ON c.id = a.company_id WHERE c.name = ?",
                String.class, COMPANY)).isEqualTo("FIRST_INTERVIEW");
        assertThat(jdbc.queryForObject("SELECT to_char(i.scheduled_at, 'HH24:MI') FROM interviews i JOIN applications a ON a.id = i.application_id JOIN companies c ON c.id = a.company_id WHERE c.name = ?",
                String.class, COMPANY)).isEqualTo("10:30");

        html = send(post("/inbox/reply").param("intent", "ATTEND").param("note", "参加します")).getResponse().getContentAsString();
        assertThat(html).contains("お世話になっております。").contains("Re: 面接");
    }

    @Test
    @DisplayName("登録の入力チェック：企業名が空・ありえない日付・回数 → 保存しない")
    void saveValidation() throws Exception {
        send(post("/inbox").param("text", "一次面接のご案内"));
        MvcResult r = send(post("/inbox/save").param("company", "").param("position", "SE")
                .param("items[0].selected", "true").param("items[0].type", "INTERVIEW").param("items[0].title", "x")
                .param("items[0].date", "3000-01-01").param("items[0].round", "99"));
        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        String html = r.getResponse().getContentAsString();
        assertThat(html).contains("is-invalid");
        assertThat(count("SELECT count(*) FROM companies WHERE name = ?")).isZero();

        r = send(post("/inbox/save").param("company", COMPANY).param("position", "SE")
                .param("items[0].selected", "true").param("items[0].type", "PARTY").param("items[0].title", "x")
                .param("items[0].date", "abc"));
        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        assertThat(count("SELECT count(*) FROM companies WHERE name = ?")).isZero();
    }

    @Test
    @DisplayName("結果がないときは貼る画面へ。空のメールはエラー（AI を呼ばない）")
    void noState() throws Exception {
        mvc.perform(get("/inbox/result").with(user(DEMO))).andExpect(redirectedUrl("/inbox"));
        mvc.perform(post("/inbox/save").with(user(DEMO)).with(csrf()).param("company", "x").param("position", "y"))
                .andExpect(redirectedUrl("/inbox"));
        String html = send(post("/inbox").param("text", "   ")).getResponse().getContentAsString();
        assertThat(html).contains("alert-danger");
    }

    @Test
    @DisplayName("送信専用のお知らせメール：返信フォームを出さず、返信を押しても AI を呼ばない。登録はたたむ")
    void noReplyNotice() throws Exception {
        send(post("/inbox").param("text", "キャリアマップ 新着メッセージ このメールは送信専用です"));
        String html = send(get("/inbox/result")).getResponse().getContentAsString();
        assertThat(html).contains("学校から新しいメッセージが届きました")
                .doesNotContain("action=\"/inbox/reply")
                .contains("<details>");   // 登録は、たたんである（open なし）
        org.mockito.Mockito.clearInvocations(aiClient);
        send(post("/inbox/reply").param("intent", "ATTEND"));
        org.mockito.Mockito.verifyNoInteractions(aiClient);
    }

    @Test
    @DisplayName("説明会の一覧：選んだものだけ登録（終わったもの・範囲外の番号は無視）→ 説明会と申込締切 → 申込メール")
    void sessionList() throws Exception {
        send(post("/inbox").param("text", "学内説明会テスト"));
        String html = send(get("/inbox/result")).getResponse().getContentAsString();
        assertThat(html).contains("テスト説明会株式会社").contains("action=\"/inbox/sessions\"");
        MvcResult r = send(post("/inbox/sessions")
                .param("picks[0].index", "0").param("picks[0].selected", "true")      // 終わった説明会
                .param("picks[1].index", "1").param("picks[1].selected", "true")
                .param("place", "HOME"));
        assertThat(r.getResponse().getRedirectedUrl()).isEqualTo("/inbox/result#apply");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM companies WHERE name = '終わった社'", Long.class)).isZero();
        assertThat(jdbc.queryForList("SELECT t.title FROM tasks t JOIN applications a ON a.id = t.application_id "
                + "JOIN companies c ON c.id = a.company_id WHERE c.name = 'テスト説明会株式会社' ORDER BY t.due_date", String.class))
                .containsExactly("説明会の申込（締切 15:30）", "会社説明会（15:30・オンライン）");
        html = send(get("/inbox/result")).getResponse().getContentAsString();
        assertThat(html).contains("テスト説明会株式会社様（オンライン／受講場所：自宅）").contains("mailto:career@school.example.jp");
        // 範囲外の番号・場所の値がおかしい → 登録しない（エラー）
        int status = send(post("/inbox/sessions").param("picks[0].index", "99").param("picks[0].selected", "true")
                .param("place", "MOON")).getResponse().getStatus();
        assertThat(status).isEqualTo(200);
    }

    @Test
    @DisplayName("説明会がすべて終わっている一覧には、お知らせを出す（一部だけなら出さない）")
    void sessionListAllOver() throws Exception {
        send(post("/inbox").param("text", "学内説明会テスト"));
        assertThat(send(get("/inbox/result")).getResponse().getContentAsString()).doesNotContain("すべて終わったか");
        send(post("/inbox").param("text", "終わった説明会だけの一覧"));
        assertThat(send(get("/inbox/result")).getResponse().getContentAsString())
                .contains("この一覧の説明会は、すべて終わったか、申込の締切が過ぎています。");
    }

    @Test
    @DisplayName("もう過ぎた日付の予定は、最初はチェックを外し「過ぎた日」と表示する")
    void pastEventsNotPreselected() throws Exception {
        send(post("/inbox").param("text", "日付が過ぎた案内"));
        String html = send(get("/inbox/result")).getResponse().getContentAsString();
        assertThat(html).contains("過ぎた日").contains("この案内の日にちは、もう過ぎています。");
        assertThat(html).containsPattern("name=\"items\\[0\\]\\.selected\" value=\"true\"(?![^>]*checked)");
        // 今日より後の予定は、いつも通りチェックが入る
        send(post("/inbox").param("text", "ふつうの面接"));
        html = send(get("/inbox/result")).getResponse().getContentAsString();
        assertThat(html).doesNotContain("過ぎた日").containsPattern("name=\"items\\[0\\]\\.selected\" value=\"true\" checked");
    }

    @Test
    @DisplayName("敬語チェック：直した文と理由を表示")
    void keigo() throws Exception {
        String html = send(post("/keigo").param("text", "山田さん、よろしくです")).getResponse().getContentAsString();
        assertThat(html).contains("山田様").contains("jt-diff-after");
        html = send(post("/keigo").param("text", "")).getResponse().getContentAsString();
        assertThat(html).contains("alert-danger");
    }

    @Test
    @DisplayName("ログインしていないと使えない")
    void requiresLogin() throws Exception {
        mvc.perform(get("/inbox")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/keigo")).andExpect(status().is3xxRedirection());
    }
}
