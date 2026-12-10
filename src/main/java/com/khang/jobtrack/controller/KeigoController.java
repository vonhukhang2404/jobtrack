package com.khang.jobtrack.controller;

import com.khang.jobtrack.ai.AiException;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.inbox.ReplyService;
import com.khang.jobtrack.service.UserService;
import com.khang.jobtrack.validation.InputLimits;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 敬語チェック：自分で書いた日本語（メール・ES・面接の答え）を、正しい敬語に直す
 *   GET  /keigo   文章を貼る
 *   POST /keigo   AI で直して、直したところと理由を表示（保存はしない）
 */
@Controller
@RequestMapping("/keigo")
public class KeigoController {

    private final UserService userService;
    private final ReplyService replyService;
    private final MessageSource messageSource;

    public KeigoController(UserService userService, ReplyService replyService, MessageSource messageSource) {
        this.userService = userService;
        this.replyService = replyService;
        this.messageSource = messageSource;
    }

    @GetMapping
    public String show(Model model) {
        model.addAttribute("maxLength", InputLimits.MEMO);
        return "keigo/index";
    }

    @PostMapping
    public String check(@AuthenticationPrincipal UserDetails userDetails,
                        @RequestParam(required = false) String text, Model model) {
        model.addAttribute("maxLength", InputLimits.MEMO);
        model.addAttribute("text", text);
        User user = userService.findByEmail(userDetails.getUsername());
        try {
            model.addAttribute("result", replyService.check(user, text));
        } catch (AiException e) {
            model.addAttribute("keigoError",
                    messageSource.getMessage(e.getCode(), e.getArgs(), LocaleContextHolder.getLocale()));
        }
        return "keigo/index";
    }
}
