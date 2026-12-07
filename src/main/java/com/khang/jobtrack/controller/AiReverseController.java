package com.khang.jobtrack.controller;

import com.khang.jobtrack.ai.AiException;
import com.khang.jobtrack.ai.ReverseQuestions;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.service.ApplicationService;
import com.khang.jobtrack.service.InterviewQuestionService;
import com.khang.jobtrack.service.ReverseQuestionService;
import com.khang.jobtrack.service.UserService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.ArrayList;
import java.util.List;

/**
 * 説明会で聞く質問（逆質問）
 *   GET  /applications/{id}/ai-reverse   説明と「質問を作る」ボタン
 *   POST /applications/{id}/ai-reverse   AI で作る（excluded があれば「別の質問」）
 * 保存はしない（AI の結果はキャッシュされる）。
 */
@Controller
@RequestMapping("/applications/{id}/ai-reverse")
public class AiReverseController {

    private final UserService userService;
    private final ApplicationService applicationService;
    private final ReverseQuestionService reverseQuestionService;

    public AiReverseController(UserService userService, ApplicationService applicationService,
                               ReverseQuestionService reverseQuestionService) {
        this.userService = userService;
        this.applicationService = applicationService;
        this.reverseQuestionService = reverseQuestionService;
    }

    @GetMapping
    public String show(@AuthenticationPrincipal UserDetails userDetails, @PathVariable Long id, Model model) {
        User user = userService.findByEmail(userDetails.getUsername());
        model.addAttribute("jobApplication", applicationService.findOwned(user, id)); // 他人の応募なら404
        return "ai/reverse";
    }

    @PostMapping
    public String generate(@AuthenticationPrincipal UserDetails userDetails, @PathVariable Long id,
                           @RequestParam(required = false) List<String> excluded, Model model) {
        User user = userService.findByEmail(userDetails.getUsername());
        model.addAttribute("jobApplication", applicationService.findOwned(user, id));
        List<String> cleaned = InterviewQuestionService.cleanExcluded(excluded);
        try {
            ReverseQuestions result = reverseQuestionService.generate(user, id, cleaned);
            model.addAttribute("result", result);
            List<String> next = new ArrayList<>(cleaned);
            result.questions().forEach(q -> next.add(q.question()));
            model.addAttribute("nextExcluded", InterviewQuestionService.cleanExcluded(next));
        } catch (AiException e) {
            model.addAttribute("aiError", e);
        }
        return "ai/reverse";
    }
}
