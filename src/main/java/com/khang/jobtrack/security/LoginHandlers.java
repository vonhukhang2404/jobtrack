package com.khang.jobtrack.security;

import com.khang.jobtrack.service.LoginAttemptService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * ログインの成功・失敗のあとの処理。
 *  - 失敗：回数を数える。理由に合わせてログイン画面のメッセージを変える
 *      ・メール未確認 → /login?unverified（確認メールの再送フォームを出す）
 *      ・ロック中     → /login?locked
 *      ・それ以外     → /login?error（メールとパスワードのどちらが違うかは言わない）
 *  - 成功：失敗回数を 0 に戻して、トップへ
 */
@Component
public class LoginHandlers implements AuthenticationFailureHandler, AuthenticationSuccessHandler {

    private final LoginAttemptService loginAttemptService;
    private final SimpleUrlAuthenticationSuccessHandler successDelegate = new SimpleUrlAuthenticationSuccessHandler("/");

    public LoginHandlers(LoginAttemptService loginAttemptService) {
        this.loginAttemptService = loginAttemptService;
        successDelegate.setAlwaysUseDefaultTargetUrl(true);
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        String target;
        if (exception instanceof DisabledException) {
            target = "/login?unverified";
        } else if (exception instanceof LockedException) {
            target = "/login?locked";
        } else {
            if (exception instanceof BadCredentialsException) {
                loginAttemptService.recordFailure(request.getParameter("email"));
            }
            target = "/login?error";
        }
        response.sendRedirect(request.getContextPath() + target);
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException, jakarta.servlet.ServletException {
        loginAttemptService.recordSuccess(authentication.getName());
        successDelegate.onAuthenticationSuccess(request, response, authentication);
    }
}
