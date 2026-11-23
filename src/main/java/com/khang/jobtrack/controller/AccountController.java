package com.khang.jobtrack.controller;

import com.khang.jobtrack.config.AppProperties;
import com.khang.jobtrack.dto.PasswordForm;
import com.khang.jobtrack.entity.TokenType;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.mail.MailException;
import com.khang.jobtrack.security.SessionTerminator;
import com.khang.jobtrack.service.AccountMailService;
import com.khang.jobtrack.service.TokenService;
import com.khang.jobtrack.service.UserService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Optional;

/**
 * ログインしていない人の会員操作：
 *  - メールアドレスの確認（リンク）と、確認メールの再送
 *  - パスワードを忘れたとき（再設定メール → 新しいパスワード）
 * 登録済みかどうかが分からないように、メールがあってもなくても同じ画面を返す。
 */
@Controller
public class AccountController {

    private static final Logger log = LoggerFactory.getLogger(AccountController.class);

    private final UserService userService;
    private final TokenService tokenService;
    private final AccountMailService accountMailService;
    private final SessionTerminator sessionTerminator;
    private final AppProperties appProperties;

    public AccountController(UserService userService, TokenService tokenService,
                             AccountMailService accountMailService, SessionTerminator sessionTerminator,
                             AppProperties appProperties) {
        this.userService = userService;
        this.tokenService = tokenService;
        this.accountMailService = accountMailService;
        this.sessionTerminator = sessionTerminator;
        this.appProperties = appProperties;
    }

    // ---- メールアドレスの確認 ----

    @GetMapping("/verify")
    public String verify(@RequestParam(required = false) String token) {
        return userService.verifyEmail(token) ? "redirect:/login?verified" : "redirect:/login?verifyInvalid";
    }

    @PostMapping("/verify/resend")
    public String resend(@RequestParam(defaultValue = "") String email) {
        userService.findOptionalByEmail(email)
                .filter(user -> !user.isEmailVerified())
                .filter(user -> !tokenService.sentRecently(user, TokenType.VERIFY_EMAIL))
                .ifPresent(user -> sendQuietly(() -> accountMailService.sendVerification(user)));
        return "redirect:/login?resent";
    }

    // ---- パスワードを忘れたとき ----

    @GetMapping("/password/forgot")
    public String forgotForm() {
        return "account/forgot";
    }

    @PostMapping("/password/forgot")
    public String forgot(@RequestParam(defaultValue = "") String email) {
        userService.findOptionalByEmail(email)
                .filter(user -> !appProperties.isDemo(user.getEmail()))   // デモ用はパスワードを変えさせない
                .filter(user -> !tokenService.sentRecently(user, TokenType.RESET_PASSWORD))
                .ifPresent(user -> sendQuietly(() -> accountMailService.sendPasswordReset(user)));
        return "redirect:/password/forgot?sent";
    }

    @GetMapping("/password/reset")
    public String resetForm(@RequestParam(required = false) String token, Model model) {
        if (tokenService.peek(token, TokenType.RESET_PASSWORD).isEmpty()) {
            model.addAttribute("invalidToken", true);
        }
        PasswordForm form = new PasswordForm();
        form.setToken(token);
        model.addAttribute("passwordForm", form);
        return "account/reset";
    }

    @PostMapping("/password/reset")
    public String reset(@Valid @ModelAttribute PasswordForm passwordForm, BindingResult result, Model model) {
        if (!passwordForm.confirmMatches()) {
            result.rejectValue("confirmPassword", "valid.password.mismatch");
        }
        if (result.hasErrors()) {
            return "account/reset";
        }
        Optional<User> user = userService.resetPassword(passwordForm.getToken(), passwordForm.getNewPassword());
        if (user.isEmpty()) {
            model.addAttribute("invalidToken", true);
            return "account/reset";
        }
        sessionTerminator.terminateAll(user.get().getEmail());   // ほかの端末のログインも終わらせる
        return "redirect:/login?reset";
    }

    /** メールが送れなくても画面は同じ（登録の有無が分からないように）。ログにだけ残す */
    private void sendQuietly(Runnable send) {
        try {
            send.run();
        } catch (MailException e) {
            log.warn("メールを送れませんでした（画面には出さない）");
        }
    }
}
