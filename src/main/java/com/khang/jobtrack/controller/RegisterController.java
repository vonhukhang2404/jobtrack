package com.khang.jobtrack.controller;

import com.khang.jobtrack.common.Messages;
import com.khang.jobtrack.dto.RegisterForm;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.mail.MailException;
import com.khang.jobtrack.service.AccountMailService;
import com.khang.jobtrack.service.UserService;
import jakarta.validation.Valid;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

@Controller
public class RegisterController {

    private final UserService userService;
    private final AccountMailService accountMailService;

    public RegisterController(UserService userService, AccountMailService accountMailService) {
        this.userService = userService;
        this.accountMailService = accountMailService;
    }

    // 名前・メールアドレスの前後の空白を取る（パスワードは空白も文字の一部なので、そのまま）
    @InitBinder
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, "name", new StringTrimmerEditor(true));
        binder.registerCustomEditor(String.class, "email", new StringTrimmerEditor(true));
    }

    // Hiện form đăng ký
    @GetMapping("/register")
    public String showForm(Model model) {
        model.addAttribute("registerForm", new RegisterForm());
        return "register";
    }

    // Xử lý khi bấm nút 登録 → lưu user (chưa xác nhận) → gửi mail xác nhận
    @PostMapping("/register")
    public String register(@Valid @ModelAttribute RegisterForm registerForm,
                           BindingResult result) {

        if (userService.isEmailTaken(registerForm.getEmail())) {
            result.rejectValue("email", "valid.email.duplicate");
        }

        if (!registerForm.confirmMatches()) {
            result.rejectValue("confirmPassword", "valid.password.mismatch");
        }

        if (result.hasErrors()) {
            return "register";
        }

        User user = userService.register(registerForm, Messages.supportedLanguage(LocaleContextHolder.getLocale()));
        try {
            accountMailService.sendVerification(user);
        } catch (MailException e) {
            // 登録はできている → ログイン画面の「確認メールを再送」から送り直せる
            return "redirect:/login?mailFailed";
        }
        return "redirect:/login?verifySent";
    }
}
