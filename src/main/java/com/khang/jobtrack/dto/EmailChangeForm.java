package com.khang.jobtrack.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 設定画面：メールアドレスの変更（新しいアドレス＋本人確認のための今のパスワード） */
public class EmailChangeForm {

    @NotBlank(message = "{valid.email.required}")
    @Email(message = "{valid.email.format}")
    @Size(max = 254, message = "{valid.email.format}")
    private String newEmail;

    /** 本人確認（パスワードが合っているかはコントローラーで確認） */
    private String currentPassword;

    public String getNewEmail() { return newEmail; }
    public void setNewEmail(String newEmail) { this.newEmail = newEmail == null ? null : newEmail.trim(); }
    public String getCurrentPassword() { return currentPassword; }
    public void setCurrentPassword(String currentPassword) { this.currentPassword = currentPassword; }
}
