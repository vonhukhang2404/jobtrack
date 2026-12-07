package com.khang.jobtrack.controller;

import com.khang.jobtrack.service.CalendarLinks;
import com.khang.jobtrack.common.TextSearch;
import java.util.List;

import com.khang.jobtrack.dto.TaskForm;
import com.khang.jobtrack.entity.Task;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.service.ApplicationService;
import com.khang.jobtrack.service.TaskService;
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

import java.time.LocalDate;

@Controller
@RequestMapping("/tasks")
public class TaskController {

    private final CalendarLinks calendarLinks;
    private final UserService userService;
    private final ApplicationService applicationService;
    private final TaskService taskService;

    public TaskController(UserService userService, ApplicationService applicationService, TaskService taskService,
                          CalendarLinks calendarLinks) {
        this.calendarLinks = calendarLinks;
        this.userService = userService;
        this.applicationService = applicationService;
        this.taskService = taskService;
    }

    @InitBinder
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @GetMapping
    public String list(@AuthenticationPrincipal UserDetails userDetails,
                       @RequestParam(required = false) String q,
                       @RequestParam(defaultValue = "all") String show,
                       Model model) {
        User user = userService.findByEmail(userDetails.getUsername());
        LocalDate today = LocalDate.now();
        List<Task> all = taskService.findAllByUser(user);
        List<Task> found = all.stream()
                .filter(t -> TextSearch.matches(q, t.getTitle(), t.getApplication().getCompany().getName(),
                        t.getApplication().getPosition()))
                .filter(t -> switch (show) {
                    case "todo" -> !t.isDone();
                    case "overdue" -> !t.isDone() && t.getDueDate().isBefore(today);
                    case "done" -> t.isDone();
                    default -> true;
                })
                .toList();
        model.addAttribute("today", today);
        model.addAttribute("tasks", found);
        model.addAttribute("totalCount", all.size());
        model.addAttribute("q", q);
        model.addAttribute("show", show);
        // 「Googleカレンダーに追加」ボタン用（Thymeleaf 3.1 は th:href の中で @bean を呼べないので、モデルで渡す）
        model.addAttribute("calendarLinks", calendarLinks);
        return "tasks/list";
    }

    @GetMapping("/new")
    public String newForm(@AuthenticationPrincipal UserDetails userDetails,
                          @RequestParam(required = false) Long applicationId, Model model) {
        User user = userService.findByEmail(userDetails.getUsername());
        TaskForm form = new TaskForm();
        if (applicationId != null) {
            // 応募の詳細画面から来たとき：その応募を選んだ状態にする（本人の応募か確認してから）
            form.setApplicationId(applicationService.findOwned(user, applicationId).getId());
        }
        model.addAttribute("taskForm", form);
        addFormOptions(model, user);
        return "tasks/form";
    }

    @PostMapping
    public String create(@AuthenticationPrincipal UserDetails userDetails,
                         @Valid @ModelAttribute TaskForm taskForm,
                         BindingResult bindingResult, Model model,
                         RedirectAttributes redirectAttributes) {
        User user = userService.findByEmail(userDetails.getUsername());

        if (bindingResult.hasErrors()) {
            addFormOptions(model, user);
            return "tasks/form";
        }
        taskService.create(user, taskForm);
        redirectAttributes.addFlashAttribute("messageKey", "flash.created");
        return "redirect:/tasks";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@AuthenticationPrincipal UserDetails userDetails,
                           @PathVariable Long id,
                           Model model) {
        User user = userService.findByEmail(userDetails.getUsername());
        Task task = taskService.findOwned(user, id);

        TaskForm form = new TaskForm();
        form.setApplicationId(task.getApplication().getId());
        form.setTitle(task.getTitle());
        form.setDueDate(task.getDueDate());
        form.setDone(task.isDone());

        model.addAttribute("taskForm", form);
        model.addAttribute("taskId", id);
        addFormOptions(model, user);
        return "tasks/form";
    }

    @PostMapping("/{id}")
    public String update(@AuthenticationPrincipal UserDetails userDetails,
                         @PathVariable Long id,
                         @Valid @ModelAttribute TaskForm taskForm,
                         BindingResult bindingResult,
                         Model model,
                         RedirectAttributes redirectAttributes) {
        User user = userService.findByEmail(userDetails.getUsername());

        if (bindingResult.hasErrors()) {
            model.addAttribute("taskId", id);
            addFormOptions(model, user);
            return "tasks/form";
        }
        taskService.update(user, id, taskForm);

        redirectAttributes.addFlashAttribute("messageKey", "flash.updated");
        return "redirect:/tasks";
    }

    @PostMapping("/{id}/delete")
    public String delete(@AuthenticationPrincipal UserDetails userDetails,
                         @PathVariable Long id,
                         RedirectAttributes redirectAttributes) {
        User user = userService.findByEmail(userDetails.getUsername());

        taskService.delete(user, id);

        redirectAttributes.addFlashAttribute("messageKey", "flash.deleted");
        return "redirect:/tasks";
    }

    @PostMapping("/{id}/toggle")
    public String toggle(@AuthenticationPrincipal UserDetails userDetails,
                         @PathVariable Long id) {
        User user = userService.findByEmail(userDetails.getUsername());

        taskService.toggle(user, id);
        return "redirect:/tasks";
    }

    private void addFormOptions(Model model, User user) {
        model.addAttribute("applications", applicationService.findAllByUser(user));
    }
}
