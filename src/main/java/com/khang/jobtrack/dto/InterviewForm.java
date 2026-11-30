package com.khang.jobtrack.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Size;
import com.khang.jobtrack.validation.InputLimits;
import com.khang.jobtrack.validation.DateRange;
import com.khang.jobtrack.entity.InterviewFormat;
import com.khang.jobtrack.entity.InterviewResult;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

public class InterviewForm {

    @NotNull(message = "{valid.application.select}")
    private Long applicationId;

    @NotNull(message = "{valid.round.required}")
    @Min(value = 1, message = "{valid.min1}")
    @Max(value = InputLimits.ROUND_MAX, message = "{valid.round.max}")
    private Integer round;

    // <input type="datetime-local"> は「2026-11-05T14:00」の形式で送られる
    @NotNull(message = "{valid.datetime.required}")
    @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm")
    @DateRange
    private LocalDateTime scheduledAt;

    @NotNull(message = "{valid.format.select}")
    private InterviewFormat format = InterviewFormat.ONLINE;

    @NotNull(message = "{valid.result.select}")
    private InterviewResult result = InterviewResult.PENDING;

    @Size(max = InputLimits.MEMO, message = "{valid.max2000}")
    private String notes;

    public Long getApplicationId() {
        return applicationId;
    }

    public void setApplicationId(Long applicationId) {
        this.applicationId = applicationId;
    }

    public Integer getRound() {
        return round;
    }

    public void setRound(Integer round) {
        this.round = round;
    }

    public LocalDateTime getScheduledAt() {
        return scheduledAt;
    }

    public void setScheduledAt(LocalDateTime scheduledAt) {
        this.scheduledAt = scheduledAt;
    }

    public InterviewFormat getFormat() {
        return format;
    }

    public void setFormat(InterviewFormat format) {
        this.format = format;
    }

    public InterviewResult getResult() {
        return result;
    }

    public void setResult(InterviewResult result) {
        this.result = result;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
