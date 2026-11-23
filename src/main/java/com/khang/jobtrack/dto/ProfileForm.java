package com.khang.jobtrack.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 設定画面：名前・メールの言語・リマインドメール */
public class ProfileForm {

    @NotBlank(message = "{valid.name.required}")
    @Size(max = 50, message = "{valid.name.max50}")
    private String name;

    @Pattern(regexp = "ja|en|vi")
    private String locale = "ja";

    private boolean reminderEnabled;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getLocale() { return locale; }
    public void setLocale(String locale) { this.locale = locale; }
    public boolean isReminderEnabled() { return reminderEnabled; }
    public void setReminderEnabled(boolean reminderEnabled) { this.reminderEnabled = reminderEnabled; }
}
