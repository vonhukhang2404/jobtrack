package com.khang.jobtrack.dto;

import com.khang.jobtrack.entity.ApplicationStatus;
import com.khang.jobtrack.inbox.MailAnalysis;
import com.khang.jobtrack.validation.DateRange;
import com.khang.jobtrack.validation.InputLimits;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * メールの読み取り結果を登録する前の確認フォーム。
 * AI の結果は間違うことがあるので、企業名・日付などは人が直してから登録する。
 */
public class MailSaveForm {

    @NotBlank(message = "{valid.companyName.required}")
    @Size(max = 100, message = "{valid.max100}")
    private String company;

    @NotBlank(message = "{valid.position.required}")
    @Size(max = 100, message = "{valid.max100}")
    private String position;

    /** 選考の状況も更新するか */
    private boolean updateStatus;

    private ApplicationStatus status;

    @Valid
    @Size(max = 10)
    private List<Item> items = new ArrayList<>();

    /**
     * 読み取り結果から初期値を作る。
     * 今日より前の日付（もう過ぎた予定）は、最初はチェックを外しておく（AI が去年の日付を返すことがあるため）。
     */
    public static MailSaveForm from(MailAnalysis a, java.time.LocalDate today) {
        MailSaveForm form = new MailSaveForm();
        form.company = a.company();
        form.position = a.position().isEmpty() ? "（職種未定）" : a.position();
        form.status = a.status();
        form.updateStatus = a.status() != null;
        for (MailAnalysis.Event e : a.events()) {
            Item item = new Item();
            item.past = e.date().isBefore(today);
            item.selected = !item.past;
            item.type = e.type();
            item.title = e.title();
            item.date = e.date();
            item.time = e.time();
            item.round = e.round();
            item.format = e.format();
            form.items.add(item);
        }
        return form;
    }

    /** 予定があって、そのすべてがもう過ぎているか */
    public boolean isAllPast() {
        return !items.isEmpty() && items.stream().allMatch(Item::isPast);
    }

    public static class Item {
        private boolean selected;
        /** もう過ぎた日付か（表示用。フォームからは受け取らない） */
        private boolean past;

        @NotNull
        private MailAnalysis.EventType type = MailAnalysis.EventType.DEADLINE;

        @NotBlank(message = "{valid.task.required}")
        @Size(max = 100, message = "{valid.max100}")
        private String title;

        @NotNull(message = "{valid.dueDate.required}")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        @DateRange
        private LocalDate date;

        @DateTimeFormat(pattern = "HH:mm")
        private LocalTime time;

        @Min(value = 1, message = "{valid.round.max}")
        @Max(value = InputLimits.ROUND_MAX, message = "{valid.round.max}")
        private int round = 1;

        private String format = "";

        public boolean isSelected() { return selected; }
        public boolean isPast() { return past; }
        public void setSelected(boolean selected) { this.selected = selected; }
        public MailAnalysis.EventType getType() { return type; }
        public void setType(MailAnalysis.EventType type) { this.type = type; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public LocalDate getDate() { return date; }
        public void setDate(LocalDate date) { this.date = date; }
        public LocalTime getTime() { return time; }
        public void setTime(LocalTime time) { this.time = time; }
        public int getRound() { return round; }
        public void setRound(int round) { this.round = round; }
        public String getFormat() { return format; }
        public void setFormat(String format) { this.format = format; }
    }

    public String getCompany() { return company; }
    public void setCompany(String company) { this.company = company; }
    public String getPosition() { return position; }
    public void setPosition(String position) { this.position = position; }
    public boolean isUpdateStatus() { return updateStatus; }
    public void setUpdateStatus(boolean updateStatus) { this.updateStatus = updateStatus; }
    public ApplicationStatus getStatus() { return status; }
    public void setStatus(ApplicationStatus status) { this.status = status; }
    public List<Item> getItems() { return items; }
    public void setItems(List<Item> items) { this.items = items; }
}
