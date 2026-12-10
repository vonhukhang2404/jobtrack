package com.khang.jobtrack.controller;

import com.khang.jobtrack.common.CsvWriter;
import com.khang.jobtrack.common.Messages;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.service.CalendarLinks;
import com.khang.jobtrack.service.ScheduleService;
import com.khang.jobtrack.service.UserService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 予定：面接と締切をまとめた一覧
 *   GET /schedule       一覧（検索できる）
 *   GET /schedule.csv   CSV で書き出す（Excel で開ける）
 * カレンダーへの追加は、1 件ずつ Google カレンダー、まとめて .ics（CalendarController）。
 */
@Controller
public class ScheduleController {

    private final UserService userService;
    private final ScheduleService scheduleService;
    private final CalendarLinks calendarLinks;
    private final Messages messages;
    private final Clock clock;

    public ScheduleController(UserService userService, ScheduleService scheduleService, CalendarLinks calendarLinks,
                              Messages messages, Clock clock) {
        this.userService = userService;
        this.scheduleService = scheduleService;
        this.calendarLinks = calendarLinks;
        this.messages = messages;
        this.clock = clock;
    }

    @GetMapping("/schedule")
    public String list(@AuthenticationPrincipal UserDetails userDetails,
                       @RequestParam(required = false) String q, Model model) {
        User user = userService.findByEmail(userDetails.getUsername());
        model.addAttribute("schedule", scheduleService.find(user, q, LocalDateTime.now(clock)));
        model.addAttribute("q", q);
        // 「Googleカレンダーに追加」ボタン用（Thymeleaf 3.1 は th:href の中で @bean を呼べないので、モデルで渡す）
        model.addAttribute("calendarLinks", calendarLinks);
        return "schedule/list";
    }

    /** 予定を CSV で書き出す。BOM 付き UTF-8（Excel で文字化けしない）。数式になる値は無害にする（CsvWriter） */
    @GetMapping("/schedule.csv")
    public ResponseEntity<byte[]> csv(@AuthenticationPrincipal UserDetails userDetails) {
        User user = userService.findByEmail(userDetails.getUsername());
        ScheduleService.Schedule s = scheduleService.find(user, null, LocalDateTime.now(clock));
        CsvWriter csv = new CsvWriter().row(messages.get("field.date"), messages.get("field.time"),
                messages.get("schedule.type"), messages.get("schedule.what"), messages.get("field.companyName"),
                messages.get("field.position"), messages.get("field.status"), messages.get("schedule.state"));
        List<ScheduleService.Item> all = new ArrayList<>(s.upcoming());
        all.addAll(s.past());
        for (ScheduleService.Item i : all) {
            boolean interview = i.type() == ScheduleService.Type.INTERVIEW;
            String state = interview
                    ? messages.get("result." + i.interview().getResult().name())
                    : messages.get(i.done() ? "schedule.state.done" : (i.overdue() ? "badge.overdue" : "schedule.state.todo"));
            csv.row(i.date().toString(), i.time() == null ? "" : i.time().toString(),
                    messages.get(interview ? "schedule.type.INTERVIEW" : "schedule.type.TASK"),
                    interview ? messages.get("schedule.round", i.round()) : i.title(),
                    i.application().getCompany().getName(), i.application().getPosition(),
                    messages.get("status." + i.application().getStatus().name()), state);
        }
        String filename = "jobtrack-schedule-" + LocalDate.now(clock) + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }
}
