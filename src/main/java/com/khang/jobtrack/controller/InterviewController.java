package com.khang.jobtrack.controller;

import com.khang.jobtrack.service.CalendarLinks;
import com.khang.jobtrack.common.TextSearch;
import java.util.Comparator;
import java.util.List;

import com.khang.jobtrack.dto.InterviewForm;
import com.khang.jobtrack.entity.Interview;
import com.khang.jobtrack.entity.InterviewFormat;
import com.khang.jobtrack.entity.InterviewResult;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.service.ApplicationService;
import com.khang.jobtrack.service.InterviewService;
import com.khang.jobtrack.service.UserService;
import jakarta.validation.Valid;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@Controller
@RequestMapping("/interviews")
public class InterviewController {

    private final CalendarLinks calendarLinks;

    private final UserService userService;
    private final ApplicationService applicationService;
    private final InterviewService interviewService;

    public InterviewController(UserService userService, ApplicationService applicationService,
                               InterviewService interviewService, CalendarLinks calendarLinks) {
        this.calendarLinks = calendarLinks;
        this.userService = userService;
        this.applicationService = applicationService;
        this.interviewService = interviewService;
    }

    @InitBinder
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @GetMapping
    public String list(@AuthenticationPrincipal UserDetails userDetails,
                       @RequestParam(required = false) String q,
                       @RequestParam(defaultValue = "all") String when,
                       Model model) {
        User user = userService.findByEmail(userDetails.getUsername());
        LocalDateTime now = LocalDateTime.now();
        List<Interview> all = interviewService.findAllByUser(user);
        List<Interview> found = all.stream()
                .filter(i -> TextSearch.matches(q, i.getApplication().getCompany().getName(),
                        i.getApplication().getPosition(), i.getNotes()))
                .filter(i -> switch (when) {
                    case "upcoming" -> !i.getScheduledAt().isBefore(now);
                    case "past" -> i.getScheduledAt().isBefore(now);
                    default -> true;
                })
                // これからの面接は近い順に並べる（ふだんは新しい順）
                .sorted("upcoming".equals(when) ? Comparator.comparing(Interview::getScheduledAt) : (a, b) -> 0)
                .toList();
        model.addAttribute("interviews", found);
        model.addAttribute("totalCount", all.size());
        model.addAttribute("q", q);
        model.addAttribute("when", when);
        model.addAttribute("now", now);
        // 「Googleカレンダーに追加」ボタン用（Thymeleaf 3.1 は th:href の中で @bean を呼べないので、モデルで渡す）
        model.addAttribute("calendarLinks", calendarLinks);
        return "interviews/list";
    }

    @GetMapping("/new")
    public String newForm(@AuthenticationPrincipal UserDetails userDetails,
                          @RequestParam(required = false) Long applicationId, Model model) {
        User user = userService.findByEmail(userDetails.getUsername());
        InterviewForm form = new InterviewForm();
        if (applicationId != null) {
            // 応募の詳細画面から来たとき：その応募を選んだ状態にする（本人の応募か確認してから）
            form.setApplicationId(applicationService.findOwned(user, applicationId).getId());
        }
        model.addAttribute("interviewForm", form);
        addFormOptions(model, user);
        return "interviews/form";
    }

    @PostMapping
    public String create(@AuthenticationPrincipal UserDetails userDetails,
                         @Valid @ModelAttribute InterviewForm interviewForm,
                         BindingResult bindingResult, Model model,
                         RedirectAttributes redirectAttributes) {
        User user = userService.findByEmail(userDetails.getUsername());

        if (canCheckDuplicate(interviewForm, bindingResult)
                && interviewService.isRoundTaken(user, interviewForm.getApplicationId(), interviewForm.getRound())) {
            bindingResult.rejectValue("round", "valid.interview.duplicate");
        }
        if (bindingResult.hasErrors()) {
            addFormOptions(model, user);
            return "interviews/form";
        }
        interviewService.create(user, interviewForm);
        redirectAttributes.addFlashAttribute("messageKey", "flash.created");
        return "redirect:/interviews";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@AuthenticationPrincipal UserDetails userDetails,
                           @PathVariable Long id, Model model) {
        User user = userService.findByEmail(userDetails.getUsername());
        Interview interview = interviewService.findOwned(user, id);

        InterviewForm form = new InterviewForm();
        form.setApplicationId(interview.getApplication().getId());
        form.setRound(interview.getRound());
        form.setScheduledAt(interview.getScheduledAt());
        form.setFormat(interview.getFormat());
        form.setResult(interview.getResult());
        form.setNotes(interview.getNotes());

        model.addAttribute("interviewForm", form);
        model.addAttribute("interviewId", id);
        addFormOptions(model, user);
        return "interviews/form";
    }

    @PostMapping("/{id}")
    public String update(@AuthenticationPrincipal UserDetails userDetails,
                         @PathVariable Long id,
                         @Valid @ModelAttribute InterviewForm interviewForm,
                         BindingResult bindingResult, Model model,
                         RedirectAttributes redirectAttributes) {
        User user = userService.findByEmail(userDetails.getUsername());

        if (canCheckDuplicate(interviewForm, bindingResult)
                && interviewService.isRoundTakenByOther(user, interviewForm.getApplicationId(),
                interviewForm.getRound(), id)) {
            bindingResult.rejectValue("round", "valid.interview.duplicate");
        }
        if (bindingResult.hasErrors()) {
            model.addAttribute("interviewId", id);
            addFormOptions(model, user);
            return "interviews/form";
        }
        interviewService.update(user, id, interviewForm);
        redirectAttributes.addFlashAttribute("messageKey", "flash.updated");
        return "redirect:/interviews";
    }

    @PostMapping("/{id}/delete")
    public String delete(@AuthenticationPrincipal UserDetails userDetails, @PathVariable Long id,
                         RedirectAttributes redirectAttributes) {
        User user = userService.findByEmail(userDetails.getUsername());
        interviewService.delete(user, id);
        redirectAttributes.addFlashAttribute("messageKey", "flash.deleted");
        return "redirect:/interviews";
    }

    // 応募と回に入力エラーがないときだけ重複チェックする
    private boolean canCheckDuplicate(InterviewForm form, BindingResult bindingResult) {
        return form.getApplicationId() != null && form.getRound() != null
                && !bindingResult.hasFieldErrors("applicationId") && !bindingResult.hasFieldErrors("round");
    }

    private void addFormOptions(Model model, User user) {
        model.addAttribute("applications", applicationService.findAllByUser(user));
        model.addAttribute("formats", InterviewFormat.values());
        model.addAttribute("results", InterviewResult.values());
    }
}
