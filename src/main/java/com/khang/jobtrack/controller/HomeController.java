package com.khang.jobtrack.controller;

import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.service.DashboardService;
import com.khang.jobtrack.service.InterviewService;
import com.khang.jobtrack.service.OnboardingService;
import com.khang.jobtrack.service.NextActionService;
import com.khang.jobtrack.inbox.InboxSamples;
import com.khang.jobtrack.validation.InputLimits;
import com.khang.jobtrack.service.UserService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import com.khang.jobtrack.entity.ApplicationStatus;
import com.khang.jobtrack.entity.Interview;

@Controller
public class HomeController {
    private final UserService userService;
    private final DashboardService dashboardService;
    private final InterviewService interviewService;
    private final OnboardingService onboardingService;
    private final NextActionService nextActionService;

    public HomeController(UserService userService, DashboardService dashboardService,
                          InterviewService interviewService,
                          OnboardingService onboardingService, NextActionService nextActionService) {
        this.nextActionService = nextActionService;
        this.onboardingService = onboardingService;
        this.userService = userService;
        this.dashboardService = dashboardService;
        this.interviewService = interviewService;
    }

    @GetMapping("/")
    public String home(@AuthenticationPrincipal UserDetails userDetails, Model model) {
        User user = userService.findByEmail(userDetails.getUsername());
        LocalDate today = LocalDate.now();

        model.addAttribute("companyCount", dashboardService.countCompanies(user));
        model.addAttribute("applicationCount", dashboardService.countApplications(user));
        model.addAttribute("upcomingTasks", dashboardService.findUpcomingTasks(user, today));
        Map<ApplicationStatus, Long> statusCounts = dashboardService.countByStatus(user);
        model.addAttribute("statusCounts", statusCounts);
        // 棒グラフの長さの基準（最大の件数、0件のときは1）
        model.addAttribute("statusMax", Math.max(1L, statusCounts.values().stream().mapToLong(Long::longValue).max().orElse(0L)));
        model.addAttribute("today", today);

        // 今後の面接
        List<Interview> upcomingInterviews = interviewService.findUpcoming(user, LocalDateTime.now());
        model.addAttribute("upcomingInterviews", upcomingInterviews);
        // 次の面接まであと何日か
        if (!upcomingInterviews.isEmpty()) {
            model.addAttribute("nextInterviewDays",
                    ChronoUnit.DAYS.between(today, upcomingInterviews.get(0).getScheduledAt().toLocalDate()));
        }
        model.addAttribute("onboarding", onboardingService.progress(user));   // はじめの一歩
        model.addAttribute("nextActions", nextActionService.find(user, LocalDateTime.now()));   // 次にやること
        // メールを貼る箱（受信箱と同じ部品）
        model.addAttribute("samples", InboxSamples.all(today));
        model.addAttribute("maxLength", InputLimits.JD_TEXT);

        return "index";
    }
}
