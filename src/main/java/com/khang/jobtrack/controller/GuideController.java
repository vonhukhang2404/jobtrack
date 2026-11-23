package com.khang.jobtrack.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** 使い方（ログインしていなくても見られる） */
@Controller
public class GuideController {
    @GetMapping("/guide")
    public String guide() {
        return "guide";
    }
}
