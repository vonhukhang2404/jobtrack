package com.khang.jobtrack.web;

import com.khang.jobtrack.dto.RegisterForm;
import com.khang.jobtrack.mail.MailService;
import com.khang.jobtrack.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** メールアドレスの変更：申請 → 新しいアドレスにリンク → 開くと変更（本物の DB、終わったらロールバック） */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EmailChangeWebTest {

    static final String OLD = "change-me@example.com";
    static final String NEW = "changed@example.com";
    static final String PASSWORD = "password123";

    @Autowired
    MockMvc mvc;

    @Autowired
    UserService userService;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    MailService mailService;

    @BeforeEach
    void createUser() {
        RegisterForm form = new RegisterForm();
        form.setName("変更テスト");
        form.setEmail(OLD);
        form.setPassword(PASSWORD);
        form.setConfirmPassword(PASSWORD);
        userService.register(form, "ja");
        jdbc.update("UPDATE users SET email_verified = TRUE WHERE email = ?", OLD);
    }

    private ResultActions requestChange(String newEmail, String password) throws Exception {
        return mvc.perform(post("/settings/email").with(csrf()).with(user(OLD))
                .param("newEmail", newEmail).param("currentPassword", password));
    }

    /** 新しいアドレスに送ったメールから、リンクのトークンを取り出す */
    private String tokenSentTo(String address) {
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(mailService).send(eq(address), anyString(), anyString(), body.capture());
        Matcher m = Pattern.compile("/email/confirm\\?token=([A-Za-z0-9_-]+)").matcher(body.getValue());
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    @Test
    @DisplayName("申請すると、新しいアドレスに確認リンク、今のアドレスにお知らせが届く。まだ変更されない")
    void requestSendsTwoMails() throws Exception {
        requestChange("  Changed@Example.com ", PASSWORD)
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/settings"));
        tokenSentTo(NEW);
        verify(mailService).send(eq(OLD), anyString(), anyString(), anyString());
        assertThat(userService.findOptionalByEmail(OLD)).isPresent();
    }

    @Test
    @DisplayName("リンクを開くと変更され、ログイン画面へ。同じリンクは 2 回使えない")
    void confirmChangesEmailOnce() throws Exception {
        requestChange(NEW, PASSWORD);
        String token = tokenSentTo(NEW);

        mvc.perform(get("/email/confirm").param("token", token))
                .andExpect(redirectedUrl("/login?emailChanged"));
        // DB を直接見る（テストでは JPA が前のユーザー情報をメモリに持っているため）
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE email = ?", Integer.class, OLD)).isZero();
        assertThat(jdbc.queryForObject("SELECT email_verified FROM users WHERE email = ?", Boolean.class, NEW)).isTrue();

        mvc.perform(get("/email/confirm").param("token", token))
                .andExpect(redirectedUrl("/login?emailChangeInvalid"));
    }

    @Test
    @DisplayName("パスワードが違う・同じアドレス・登録済みのアドレスは、入力欄のエラー。メールは送らない")
    void rejectsBadRequests() throws Exception {
        requestChange(NEW, "wrong-password")
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("emailChangeForm", "currentPassword"));
        requestChange(OLD, PASSWORD)
                .andExpect(model().attributeHasFieldErrors("emailChangeForm", "newEmail"));
        requestChange("demo@jobtrack.local", PASSWORD)
                .andExpect(model().attributeHasFieldErrors("emailChangeForm", "newEmail"));
        requestChange("not-an-email", PASSWORD)
                .andExpect(model().attributeHasFieldErrors("emailChangeForm", "newEmail"));
        verify(mailService, never()).send(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("1 分以内の連続申請はできない")
    void tooSoon() throws Exception {
        requestChange(NEW, PASSWORD).andExpect(redirectedUrl("/settings"));
        requestChange("other@example.com", PASSWORD)
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("emailChangeForm", "newEmail"));
    }

    @Test
    @DisplayName("期限切れ・でたらめなトークンは無効")
    void expiredOrUnknownToken() throws Exception {
        requestChange(NEW, PASSWORD);
        String token = tokenSentTo(NEW);
        jdbc.update("UPDATE email_changes SET expires_at = CURRENT_TIMESTAMP - INTERVAL '1 minute'");

        mvc.perform(get("/email/confirm").param("token", token))
                .andExpect(redirectedUrl("/login?emailChangeInvalid"));
        mvc.perform(get("/email/confirm").param("token", "nonsense"))
                .andExpect(redirectedUrl("/login?emailChangeInvalid"));
        assertThat(userService.findOptionalByEmail(OLD)).isPresent();
    }

    @Test
    @DisplayName("申請のあとで、ほかの人がそのアドレスで登録したら変更しない")
    void takenBeforeConfirm() throws Exception {
        requestChange(NEW, PASSWORD);
        String token = tokenSentTo(NEW);
        RegisterForm other = new RegisterForm();
        other.setName("別の人");
        other.setEmail(NEW);
        other.setPassword(PASSWORD);
        other.setConfirmPassword(PASSWORD);
        userService.register(other, "ja");

        mvc.perform(get("/email/confirm").param("token", token))
                .andExpect(redirectedUrl("/login?emailChangeTaken"));
        assertThat(userService.findOptionalByEmail(OLD)).isPresent();
    }

    @Test
    @DisplayName("お試し用アカウントは変更できない")
    void demoBlocked() throws Exception {
        mvc.perform(post("/settings/email").with(csrf()).with(user("demo@jobtrack.local"))
                        .param("newEmail", NEW).param("currentPassword", PASSWORD))
                .andExpect(redirectedUrl("/settings"));
        verify(mailService, never()).send(anyString(), anyString(), anyString(), anyString());
    }
}
