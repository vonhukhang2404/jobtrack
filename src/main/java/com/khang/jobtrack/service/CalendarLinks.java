package com.khang.jobtrack.service;

import com.khang.jobtrack.config.AppProperties;
import com.khang.jobtrack.entity.Interview;
import com.khang.jobtrack.entity.Task;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 「Googleカレンダーに追加」のリンクを作る（画面からは ${@calendarLinks.task(t)} で使う）。
 * Google が用意している予定作成画面の URL に、件名・日時・説明を入れるだけ。
 * ログイン連携（OAuth）やカレンダーの読み書き権限はいらない：保存するかは本人が Google の画面で決める。
 * .ics のまとめて出力とちがい、1 件ずつスマホからすぐ追加できる。
 */
@Component("calendarLinks")
public class CalendarLinks {

    private static final String BASE = "https://calendar.google.com/calendar/render?action=TEMPLATE";
    private static final DateTimeFormatter LOCAL_DT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final int MAX_DETAILS = 800; // URL が長くなりすぎないように

    private final AppProperties appProperties;

    public CalendarLinks(AppProperties appProperties) {
        this.appProperties = appProperties;
    }

    /** 面接：開始時刻から 1 時間の予定 */
    public String interview(Interview i) {
        LocalDateTime start = i.getScheduledAt();
        LocalDateTime end = start.plus(ShiftService.INTERVIEW_DURATION);
        String title = "【面接" + i.getRound() + "次】" + i.getApplication().getCompany().getName();
        String details = i.getApplication().getPosition()
                + (i.getNotes() == null ? "" : "\n" + i.getNotes())
                + "\n\n" + appLink(i.getApplication().getId());
        return build(title, start.format(LOCAL_DT) + "/" + end.format(LOCAL_DT), details);
    }

    /** タスク：期限日の終日の予定（終わりは翌日。終日予定の決まり） */
    public String task(Task t) {
        String title = "【期限】" + t.getTitle() + "（" + t.getApplication().getCompany().getName() + "）";
        String dates = t.getDueDate().format(DATE) + "/" + t.getDueDate().plusDays(1).format(DATE);
        String details = t.getApplication().getPosition() + "\n\n" + appLink(t.getApplication().getId());
        return build(title, dates, details);
    }

    private String appLink(Long applicationId) {
        return appProperties.baseUrl() + "/applications/" + applicationId;
    }

    private static String build(String title, String dates, String details) {
        String d = details.length() > MAX_DETAILS ? details.substring(0, MAX_DETAILS) + "…" : details;
        return BASE
                + "&text=" + enc(title)
                + "&dates=" + dates
                + "&ctz=Asia/Tokyo"
                + "&details=" + enc(d);
    }

    // URL 用に変換（空白は + ではなく %20 に：Google の画面で + がそのまま出ないように）
    static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
