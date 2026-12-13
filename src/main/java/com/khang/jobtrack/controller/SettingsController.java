package com.khang.jobtrack.controller;

import org.slf4j.LoggerFactory;
import org.slf4j.Logger;
import org.springframework.dao.DataAccessException;
import com.khang.jobtrack.service.DemoDataService;
import com.khang.jobtrack.service.EmailChangeService;
import com.khang.jobtrack.service.StudentProfileService;
import com.khang.jobtrack.mail.MailException;
import com.khang.jobtrack.dto.EmailChangeForm;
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

    private static final Logger log = LoggerFactory.getLogger(SettingsController.class);

    private final UserService userService;
    private final EmailChangeService emailChangeService;
    private final StudentProfileService studentProfileService;
    private final DemoDataService demoDataService;
    private final AiUsageService aiUsageService;
    private final SessionTerminator sessionTerminator;
    private final AppProperties appProperties;
    private final Messages messages;

    public SettingsController(UserService userService, EmailChangeService emailChangeService, AiUsageService aiUsageService,
                              SessionTerminator sessionTerminator, AppProperties appProperties, Messages messages,
                              DemoDataService demoDataService, StudentProfileService studentProfileService) {
        this.studentProfileService = studentProfileService;
        this.demoDataService = demoDataService;
        this.userService = userService;
        this.emailChangeService = emailChangeService;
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
        userService.updateProfile(user, profileForm.getName(), profileForm.getLocale());
        studentProfileService.save(user, new StudentProfileService.Profile(profileForm.getJlpt(),
                profileForm.getCourseYears(), profileForm.getStudentNumber(), profileForm.getClassName()));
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

    /** メールアドレスの変更：新しいアドレスに確認リンクを送る（リンクを開くまで変更しない） */
    @PostMapping("/email")
    public String requestEmailChange(@AuthenticationPrincipal UserDetails userDetails,
                                     @Valid @ModelAttribute EmailChangeForm emailChangeForm, BindingResult result,
                                     Model model, RedirectAttributes redirectAttributes) {
        User user = userService.findByEmail(userDetails.getUsername());
        if (isDemo(user)) {
            return demoBlocked(redirectAttributes);
        }
        if (!userService.passwordMatches(user, emailChangeForm.getCurrentPassword())) {
            result.rejectValue("currentPassword", "valid.password.current");
        }
        if (result.hasErrors()) {
            return renderWithEmailErrors(user, model);
        }
        EmailChangeService.RequestResult outcome;
        try {
            outcome = emailChangeService.request(user, emailChangeForm.getNewEmail());
        } catch (MailException e) {
            log.warn("email change mail failed: user={}", user.getId(), e);
            redirectAttributes.addFlashAttribute("errorMessage", messages.get("settings.email.mailFailed"));
            return "redirect:/settings#email";
        } catch (DataAccessException e) {
            // DB にまだ表（05_email_change.sql）がないとき。ほかの機能は使えるようにして、ここだけ止める
            log.error("email change unavailable", e);
            redirectAttributes.addFlashAttribute("errorMessage", messages.get("settings.email.unavailable"));
            return "redirect:/settings#email";
        }
        switch (outcome) {
            case SAME_EMAIL -> result.rejectValue("newEmail", "settings.email.same");
            case TAKEN -> result.rejectValue("newEmail", "valid.email.duplicate");
            case TOO_SOON -> result.rejectValue("newEmail", "settings.email.tooSoon");
            case SENT -> {
                redirectAttributes.addFlashAttribute("message",
                        messages.get("settings.email.sent", UserService.normalizeEmail(emailChangeForm.getNewEmail())));
                return "redirect:/settings";
            }
        }
        return renderWithEmailErrors(user, model);
    }

    private String renderWithEmailErrors(User user, Model model) {
        model.addAttribute("profileForm", profileOf(user));
        model.addAttribute("passwordForm", new PasswordForm());
        model.addAttribute("emailOpen", true);
        return render(user, model);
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
        model.addAttribute("studentProfileAvailable", studentProfileService.available());
        model.addAttribute("jlptLevels", StudentProfileService.JLPT_LEVELS);
        if (!model.containsAttribute("emailChangeForm")) {
            model.addAttribute("emailChangeForm", new EmailChangeForm());
        }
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
        StudentProfileService.Profile sp = studentProfileService.get(user);
        profile.setJlpt(sp.jlpt() == null ? "" : sp.jlpt());
        profile.setCourseYears(sp.courseYears());
        profile.setStudentNumber(sp.studentNumber());
        profile.setClassName(sp.className());
        return profile;
    }

    /**
     * お試し用アカウントだけ：データを最初の状態に戻す（展示会で、ほかの人が消したり変えたりしたとき用）。
     * AI の利用回数は戻さない。1 分以内に続けては戻せない。
     */
    @PostMapping("/demo-reset")
    public String resetDemo(@AuthenticationPrincipal UserDetails userDetails, RedirectAttributes redirectAttributes) {
        User user = userService.findByEmail(userDetails.getUsername());
        if (!isDemo(user)) {
            return "redirect:/settings";   // 本人のアカウントは消さない
        }
        if (demoDataService.resetByDemoUser()) {
            redirectAttributes.addFlashAttribute("message", messages.get("settings.demoReset.done"));
            return "redirect:/";
        }
        redirectAttributes.addFlashAttribute("errorMessage", messages.get("settings.demoReset.tooSoon"));
        return "redirect:/settings";
    }

    /** お試し用アカウントだけ：データを空にする（実際の企業のメールだけで見せるとき用） */
    @PostMapping("/demo-clear")
    public String clearDemo(@AuthenticationPrincipal UserDetails userDetails, RedirectAttributes redirectAttributes) {
        User user = userService.findByEmail(userDetails.getUsername());
        if (!isDemo(user)) {
            return "redirect:/settings";   // 本人のアカウントは消さない
        }
        demoDataService.clearByDemoUser();
        redirectAttributes.addFlashAttribute("message", messages.get("settings.demoClear.done"));
        return "redirect:/inbox";
    }

    private boolean isDemo(User user) {
        return appProperties.isDemo(user.getEmail());
    }

    private String demoBlocked(RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("errorMessage", messages.get("settings.demoBlocked"));
        return "redirect:/settings";
    }
}
