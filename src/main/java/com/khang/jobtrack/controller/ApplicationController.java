package com.khang.jobtrack.controller;

import com.khang.jobtrack.common.CsvWriter;
import com.khang.jobtrack.common.Messages;
import com.khang.jobtrack.dto.ApplicationForm;
import com.khang.jobtrack.service.InterviewService;
import com.khang.jobtrack.service.TaskService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import com.khang.jobtrack.entity.Application;
import com.khang.jobtrack.entity.ApplicationStatus;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.service.ApplicationService;
import com.khang.jobtrack.service.CompanyService;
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

@Controller
@RequestMapping("/applications")
public class ApplicationController {
    private final UserService userService;
    private final ApplicationService applicationService;
    private final CompanyService companyService;
    private final InterviewService interviewService;
    private final TaskService taskService;
    private final Messages messages;
    private final Clock clock;

    public ApplicationController(UserService userService, ApplicationService applicationService, CompanyService companyService,
                                 InterviewService interviewService, TaskService taskService, Messages messages, Clock clock) {
        this.interviewService = interviewService;
        this.taskService = taskService;
        this.messages = messages;
        this.clock = clock;
        this.userService = userService;
        this.applicationService = applicationService;
        this.companyService = companyService;
    }

    @InitBinder
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @GetMapping
    public String list(@AuthenticationPrincipal UserDetails userDetails,
                       @RequestParam(required = false) String q,
                       @RequestParam(required = false) ApplicationStatus status,
                       @RequestParam(defaultValue = "NEW") ApplicationService.Sort sort,
                       Model model) {
        User user = userService.findByEmail(userDetails.getUsername());
        List<Application> all = applicationService.findAllByUser(user);
        model.addAttribute("applications", ApplicationService.filter(all, q, status, sort));
        model.addAttribute("totalCount", all.size());
        model.addAttribute("q", q);
        model.addAttribute("status", status);
        model.addAttribute("sort", sort);
        model.addAttribute("statuses", ApplicationStatus.values());
        model.addAttribute("sorts", ApplicationService.Sort.values());
        return "applications/list";
    }

    /** 応募一覧を CSV で書き出す（今の絞り込み条件のまま）。Excel で開けるように BOM 付き UTF-8 */
    @GetMapping(value = "/export.csv")
    public ResponseEntity<byte[]> exportCsv(@AuthenticationPrincipal UserDetails userDetails,
                                            @RequestParam(required = false) String q,
                                            @RequestParam(required = false) ApplicationStatus status,
                                            @RequestParam(defaultValue = "NEW") ApplicationService.Sort sort) {
        User user = userService.findByEmail(userDetails.getUsername());
        CsvWriter csv = new CsvWriter().row(
                messages.get("field.companyName"), messages.get("field.industry"), messages.get("field.position"),
                messages.get("field.status"), messages.get("field.appliedAt"), "URL");
        for (Application a : applicationService.search(user, q, status, sort)) {
            csv.row(a.getCompany().getName(), a.getCompany().getIndustry(), a.getPosition(),
                    messages.get("status." + a.getStatus().name()),
                    a.getAppliedAt() == null ? "" : a.getAppliedAt().toString(),
                    a.getCompany().getUrl());
        }
        String filename = "jobtrack-applications-" + LocalDate.now(clock) + ".csv";
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename).build().toString())
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** 応募の詳細：企業・求人票・面接・タスク・AI のメニューを1画面で */
    @GetMapping("/{id}")
    public String detail(@AuthenticationPrincipal UserDetails userDetails, @PathVariable Long id, Model model) {
        User user = userService.findByEmail(userDetails.getUsername());
        Application application = applicationService.findOwned(user, id);
        model.addAttribute("jobApplication", application);   // "application" は Thymeleaf の予約語と重なるので別名
        model.addAttribute("interviews", interviewService.findByApplication(application));
        model.addAttribute("tasks", taskService.findByApplication(application));
        model.addAttribute("today", LocalDate.now(clock));
        return "applications/detail";
    }

    @GetMapping("/new")
    public String newForm(@AuthenticationPrincipal UserDetails userDetails, Model model) {
        User user = userService.findByEmail(userDetails.getUsername());
        model.addAttribute("applicationForm", new ApplicationForm());
        addFormOptions(model, user);
        return "applications/form";
    }

    @PostMapping
    public String create(@AuthenticationPrincipal UserDetails userDetails,
                         @Valid @ModelAttribute ApplicationForm applicationForm,
                         BindingResult bindingResult, Model model,
                         RedirectAttributes redirectAttributes) {
        User user = userService.findByEmail(userDetails.getUsername());

        if (bindingResult.hasErrors()) {
            addFormOptions(model, user);
            return "applications/form";
        }
        applicationService.create(user, applicationForm);
        redirectAttributes.addFlashAttribute("messageKey", "flash.created");
        return "redirect:/applications";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@AuthenticationPrincipal UserDetails userDetails,
                           @PathVariable Long id,
                           Model model) {
        User user = userService.findByEmail(userDetails.getUsername());
        Application application = applicationService.findOwned(user, id);

        ApplicationForm form = new ApplicationForm();
        form.setCompanyId(application.getCompany().getId());
        form.setPosition(application.getPosition());
        form.setStatus(application.getStatus());
        form.setAppliedAt(application.getAppliedAt());
        form.setJdText(application.getJdText());

        model.addAttribute("applicationForm", form);
        model.addAttribute("applicationId", id);
        addFormOptions(model, user);
        return "applications/form";
    }

    @PostMapping("/{id}")
    public String update(@AuthenticationPrincipal UserDetails userDetails,
                         @PathVariable Long id,
                         @Valid @ModelAttribute ApplicationForm applicationForm,
                         BindingResult bindingResult,
                         Model model,
                         RedirectAttributes redirectAttributes) {
        User user = userService.findByEmail(userDetails.getUsername());

        if (bindingResult.hasErrors()) {
            model.addAttribute("applicationId", id);
            addFormOptions(model, user);
            return "applications/form";
        }
        applicationService.update(user, id, applicationForm);

        redirectAttributes.addFlashAttribute("messageKey", "flash.updated");
        return "redirect:/applications/" + id;
    }

    @PostMapping("/{id}/delete")
    public String delete(@AuthenticationPrincipal UserDetails userDetails,
                         @PathVariable Long id,
                         RedirectAttributes redirectAttributes) {
        User user = userService.findByEmail(userDetails.getUsername());

        applicationService.delete(user, id);

        redirectAttributes.addFlashAttribute("messageKey", "flash.deleted");
        return "redirect:/applications";
    }

    private void addFormOptions(Model model, User user) {
        model.addAttribute("companies", companyService.findAllByUser(user));
        model.addAttribute("statuses", ApplicationStatus.values());
    }
}