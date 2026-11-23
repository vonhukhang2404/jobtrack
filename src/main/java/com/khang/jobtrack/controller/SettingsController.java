package com.khang.jobtrack.controller;

import com.khang.jobtrack.common.Messages;
import com.khang.jobtrack.config.AppProperties;
import com.khang.jobtrack.dto.PasswordForm;
import com.khang.jobtrack.dto.ProfileForm;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.security.SessionTerminator;
import com.khang.jobtrack.service.AiUsageService;
import com.khang.jobtrack.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** 設定：名前・メールの言語・リマインド、パスワードの変更、退会 */
@Controller
@RequestMapping("/settings")
public class SettingsController {

    private final UserService userService;
    private final AiUsageService aiUsageService;
    private final SessionTerminator sessionTerminator;
    private final AppProperties appProperties;
    private final Messages messages;

    public SettingsController(UserService userService, AiUsageService aiUsageService,
                              SessionTerminator sessionTerminator, AppProperties appProperties, Messages messages) {
        this.userService = userService;
        this.aiUsageService = aiUsageService;
        this.sessionTerminator = sessionTerminator;
        this.appProperties = appProperties;
        this.messages = messages;
    }

    @GetMapping
    public String show(@AuthenticationPrincipal UserDetails userDetails, Model model) {
        User user = userService.findByEmail(userDetails.getUsername());
        model.addAttribute("profileForm", profileOf(user));
        model.addAttribute("passwordForm", new PasswordForm());
        return render(user, model);
    }

    @PostMapping("/profile")
    public String updateProfile(@AuthenticationPrincipal UserDetails userDetails,
                                @Valid @ModelAttribute ProfileForm profileForm, BindingResult result,
                                Model model, RedirectAttributes redirectAttributes) {
        User user = userService.findByEmail(userDetails.getUsername());
        if (isDemo(user)) {
            return demoBlocked(redirectAttributes);
        }
        if (result.hasErrors()) {
            model.addAttribute("passwordForm", new PasswordForm());
            return render(user, model);
        }
        userService.updateProfile(user, profileForm.getName(), profileForm.getLocale(), profileForm.isReminderEnabled());
        redirectAttributes.addFlashAttribute("message", messages.get("settings.saved"));
        return "redirect:/settings";
    }

    @PostMapping("/password")
    public String changePassword(@AuthenticationPrincipal UserDetails userDetails,
                                 @Valid @ModelAttribute PasswordForm passwordForm, BindingResult result,
                                 HttpServletRequest request, Model model, RedirectAttributes redirectAttributes) {
        User user = userService.findByEmail(userDetails.getUsername());
        if (isDemo(user)) {
            return demoBlocked(redirectAttributes);
        }
        if (!userService.passwordMatches(user, passwordForm.getCurrentPassword())) {
            result.rejectValue("currentPassword", "valid.password.current");
        }
        if (!passwordForm.confirmMatches()) {
            result.rejectValue("confirmPassword", "valid.password.mismatch");
        }
        if (result.hasErrors()) {
            model.addAttribute("profileForm", profileOf(user));
            return render(user, model);
        }
        userService.changePassword(user, passwordForm.getNewPassword());
        sessionTerminator.terminateOthers(user.getEmail(), request);   // ほかの端末はログアウト
        redirectAttributes.addFlashAttribute("message", messages.get("settings.passwordChanged"));
        return "redirect:/settings";
    }

    @PostMapping("/delete")
    public String deleteAccount(@AuthenticationPrincipal UserDetails userDetails,
                                @RequestParam(defaultValue = "") String password,
                                HttpServletRequest request, HttpServletResponse response,
                                Authentication authentication, RedirectAttributes redirectAttributes) {
        User user = userService.findByEmail(userDetails.getUsername());
        if (isDemo(user)) {
            return demoBlocked(redirectAttributes);
        }
        if (!userService.passwordMatches(user, password)) {
            redirectAttributes.addFlashAttribute("deleteError", messages.get("valid.password.current"));
            return "redirect:/settings#delete";
        }
        userService.delete(user);
        new SecurityContextLogoutHandler().logout(request, response, authentication);
        sessionTerminator.terminateAll(user.getEmail());
        return "redirect:/login?deleted";
    }

    private String render(User user, Model model) {
        model.addAttribute("user", user);
        model.addAttribute("isDemo", isDemo(user));
        model.addAttribute("aiUsed", aiUsageService.usedToday(user));
        model.addAttribute("aiLimit", aiUsageService.getDailyLimit());
        return "settings";
    }

    private ProfileForm profileOf(User user) {
        ProfileForm profile = new ProfileForm();
        profile.setName(user.getName());
        profile.setLocale(user.getLocale());
        profile.setReminderEnabled(user.isReminderEnabled());
        return profile;
    }

    private boolean isDemo(User user) {
        return appProperties.isDemo(user.getEmail());
    }

    private String demoBlocked(RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("errorMessage", messages.get("settings.demoBlocked"));
        return "redirect:/settings";
    }
}
