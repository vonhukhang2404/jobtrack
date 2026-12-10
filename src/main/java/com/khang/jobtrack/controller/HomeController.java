package com.khang.jobtrack.controller;

import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.inbox.InboxSamples;
import com.khang.jobtrack.service.NextActionService;
import com.khang.jobtrack.service.UserService;
import com.khang.jobtrack.validation.InputLimits;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * トップ画面：やることは 2 つだけ
 *   左：届いたメールを貼る（このアプリの入り口）
 *   右：次にやること（期限切れ・近い面接・近い締切・結果の記録）。全部の予定は「予定」の画面
 */
@Controller
public class HomeController {

    private final UserService userService;
    private final NextActionService nextActionService;
    private final Clock clock;

    public HomeController(UserService userService, NextActionService nextActionService,
                          Clock clock) {
        this.userService = userService;
        this.nextActionService = nextActionService;
        this.clock = clock;
    }

    @GetMapping("/")
    public String home(@AuthenticationPrincipal UserDetails userDetails, Model model) {
        User user = userService.findByEmail(userDetails.getUsername());
        LocalDateTime now = LocalDateTime.now(clock);
        model.addAttribute("today", now.toLocalDate());
        model.addAttribute("nextActions", nextActionService.find(user, now));
        // メールを貼る箱（「メールを読む」と同じ部品）
        model.addAttribute("samples", InboxSamples.all(now.toLocalDate()));
        model.addAttribute("maxLength", InputLimits.JD_TEXT);
        return "index";
    }
}
