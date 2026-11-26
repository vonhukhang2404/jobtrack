package com.khang.jobtrack.web;

import com.khang.jobtrack.mail.MailService;
import com.khang.jobtrack.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 画面を通したテスト（本物の DB を使う。終わったらロールバック）。
 * メールは送らずに、送ろうとした内容を確認する。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AccountWebTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    UserRepository userRepository;

    @MockitoBean
    MailService mailService;

    @Test
    @DisplayName("セキュリティのヘッダー（CSP・Referrer-Policy・クリックジャッキング対策）")
    void securityHeaders() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.containsString("script-src 'self'")))
                .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.containsString("frame-ancestors 'none'")))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("X-Frame-Options", "DENY"));
    }

    @Test
    @DisplayName("ログインしていなければログイン画面へ。使い方はログインなしで見られる")
    void requiresLogin() throws Exception {
        mvc.perform(get("/applications")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/guide")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("cron：秘密の文字列がなければ 404（存在を知らせない）")
    void cronNeedsSecret() throws Exception {
        mvc.perform(get("/internal/cron/daily")).andExpect(status().isNotFound());
        mvc.perform(get("/internal/cron/daily").header("Authorization", "Bearer wrong")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("登録 → 確認メールのリンク → 確認済み。リンクは1回だけ")
    void registerAndVerify() throws Exception {
        mvc.perform(post("/register").with(csrf())
                        .param("name", "テスト").param("email", "  WebTest@Example.com ").param("password", "password-123")
                        .param("confirmPassword", "password-123"))
                .andExpect(redirectedUrl("/login?verifySent"));

        var user = userRepository.findByEmail("webtest@example.com").orElseThrow();   // 小文字・空白なしで保存
        assertThat(user.isEmailVerified()).isFalse();

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(mailService).send(eq("webtest@example.com"), eq("テスト"), anyString(), body.capture());
        Matcher m = Pattern.compile("/verify\\?token=([A-Za-z0-9_-]+)").matcher(body.getValue());
        assertThat(m.find()).isTrue();

        mvc.perform(get("/verify").param("token", m.group(1))).andExpect(redirectedUrl("/login?verified"));
        assertThat(userRepository.findByEmail("webtest@example.com").orElseThrow().isEmailVerified()).isTrue();
        mvc.perform(get("/verify").param("token", m.group(1))).andExpect(redirectedUrl("/login?verifyInvalid"));
    }

    @Test
    @DisplayName("登録：確認用のパスワードが違うと登録しない")
    void registerRejectsMismatchedPassword() throws Exception {
        mvc.perform(post("/register").with(csrf())
                        .param("name", "テスト").param("email", "mismatch@example.com")
                        .param("password", "password-123").param("confirmPassword", "password-124"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("registerForm", "confirmPassword"));
        assertThat(userRepository.findByEmail("mismatch@example.com")).isEmpty();
        org.mockito.Mockito.verifyNoInteractions(mailService);
    }

    @Test
    @DisplayName("パスワードを忘れた：登録がないメールでも同じ画面（登録の有無を知らせない）")
    void forgotDoesNotRevealAccounts() throws Exception {
        mvc.perform(post("/password/forgot").with(csrf()).param("email", "nobody@example.com"))
                .andExpect(redirectedUrl("/password/forgot?sent"));
        org.mockito.Mockito.verifyNoInteractions(mailService);
    }

    @Test
    @DisplayName("お試し用アカウントはパスワード変更・退会ができない")
    void demoCannotChangePasswordOrDelete() throws Exception {
        mvc.perform(post("/settings/password").with(csrf()).with(user("demo@jobtrack.local"))
                        .param("currentPassword", "password123").param("newPassword", "new-password-1")
                        .param("confirmPassword", "new-password-1"))
                .andExpect(redirectedUrl("/settings"))
                .andExpect(flash().attributeExists("errorMessage"));
        mvc.perform(post("/settings/delete").with(csrf()).with(user("demo@jobtrack.local")).param("password", "password123"))
                .andExpect(redirectedUrl("/settings"));
        assertThat(userRepository.findByEmail("demo@jobtrack.local")).isPresent();
    }
}
