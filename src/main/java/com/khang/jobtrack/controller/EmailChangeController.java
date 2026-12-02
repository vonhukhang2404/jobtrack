package com.khang.jobtrack.controller;

import com.khang.jobtrack.security.SessionTerminator;
import com.khang.jobtrack.service.EmailChangeService;
import com.khang.jobtrack.service.EmailChangeService.Confirmation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 新しいアドレスに届いたリンクを開いたとき（ログインしていなくても開ける：スマホのメールから開くことが多いため）。
 * 変更できたら、前のアドレスでログインしていた端末はすべてログアウトして、新しいアドレスでログインし直してもらう。
 */
@Controller
public class EmailChangeController {

    private static final Logger log = LoggerFactory.getLogger(EmailChangeController.class);

    private final EmailChangeService emailChangeService;
    private final SessionTerminator sessionTerminator;

    public EmailChangeController(EmailChangeService emailChangeService, SessionTerminator sessionTerminator) {
        this.emailChangeService = emailChangeService;
        this.sessionTerminator = sessionTerminator;
    }

    @GetMapping("/email/confirm")
    public String confirm(@RequestParam(required = false) String token,
                          HttpServletRequest request, HttpServletResponse response) {
        Confirmation result;
        try {
            result = emailChangeService.confirm(token);
        } catch (DataAccessException e) {
            log.error("email change confirm failed", e);
            return "redirect:/login?emailChangeInvalid";
        }
        return switch (result.status()) {
            case INVALID -> "redirect:/login?emailChangeInvalid";
            case TAKEN -> "redirect:/login?emailChangeTaken";
            case CHANGED -> {
                // ログイン名（メールアドレス）が変わったので、今の端末もほかの端末もログアウト
                new SecurityContextLogoutHandler().logout(request, response, SecurityContextHolder.getContext().getAuthentication());
                sessionTerminator.terminateAll(result.oldEmail());
                yield "redirect:/login?emailChanged";
            }
        };
    }
}
